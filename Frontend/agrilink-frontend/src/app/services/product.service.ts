import { Injectable, effect, inject, signal } from '@angular/core';
import { Observable, EMPTY, Subscription, catchError, expand, forkJoin, map, of, reduce, switchMap, tap, throwError } from 'rxjs';
import { Product, FarmerOffer, Harvest, FarmerProfile } from '../models/product.model';
import { AgriculturalApiService } from './agricultural-api.service';
import { AuthService } from './auth.service';
import {
  Ms2StatutRecolte,
  OffreCreationDTO,
  OffreReponseDTO,
  ProduitCreationDTO,
  ProduitReponseDTO,
  RecolteCreationDTO,
  RecolteReponseDTO,
  toFrontCategory,
  toFrontHarvestStatus,
  toFrontOfferStatus,
} from '../models/ms2.model';

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const DEFAULT_PRODUCT_IMAGE =
  'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=600&q=80';
const DEFAULT_FARMER_AVATAR =
  'https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?w=120&q=80';

@Injectable({
  providedIn: 'root'
})
export class ProductService {
  private readonly ms2Api = inject(AgriculturalApiService);
  private readonly authService = inject(AuthService);

  readonly backendConnected = signal<boolean>(false);
  readonly isLoading = signal<boolean>(false);
  readonly lastError = signal<string | null>(null);

  private readonly products = signal<Product[]>([]);
  private readonly farmerProducts = signal<Product[]>([]);
  private readonly harvests = signal<Harvest[]>([]);
  private readonly farmers = signal<FarmerProfile[]>([]);
  readonly farmerError = signal('');
  private farmerLoad?: Subscription;
  private catalogLoad?: Subscription;

  constructor() {
    effect(() => {
      const session = this.authService.session();
      this.farmerProducts.set([]);
      this.harvests.set([]);
      this.farmers.set([]);
      const id = this.getActiveFarmerUuid();
      if (id && session) {
        this.ensureAuthenticatedFarmerProfile(id, session.fullName || session.username || 'Agriculteur');
      }
      this.loadFarmerDataFromBackend();
    });
  }

  isUuid(value?: string | null): boolean { return !!value && UUID_REGEX.test(value); }

  getActiveFarmerUuid(): string | null {
    const session = this.authService.session();
    return session?.primaryRole === 'AGRICULTEUR' && this.isUuid(session.keycloakId)
      ? session.keycloakId : null;
  }

  getCurrentFarmer() { return this.getFarmerInfo(this.getActiveFarmerUuid() ?? ''); }
  getProducts() { return this.products(); }
  getFarmerProducts() { return this.farmerProducts(); }
  getRelatedProducts(id: string, limit = 4) {
    return this.products().filter(p => p.id !== id).slice(0, limit);
  }
  getOffersByFarmer(id: string) {
    return this.farmerProducts().flatMap(product =>
      product.offers.filter(o => o.farmerId === id).map(offer => ({ product, offer })));
  }
  getHarvestsByFarmer(id: string) { return this.harvests().filter(h => h.farmerId === id); }

  private publishedOffers() {
    const page = (index: number) => this.ms2Api.getMarketplaceOffers({ page: index, size: 100 });
    return page(0).pipe(
      expand(p => p.number + 1 < p.totalPages ? page(p.number + 1) : EMPTY),
      reduce((all, p) => {
        for (const offer of p.content) {
          if (offer.statut === 'PUBLIEE') all.set(offer.id, offer);
        }
        return all;
      }, new Map<string, OffreReponseDTO>()),
      map(all => [...all.values()]),
    );
  }

  private joinProducts(products: ProduitReponseDTO[], offers: OffreReponseDTO[]): Product[] {
    const byProduct = new Map<string, FarmerOffer[]>();
    for (const dto of offers) {
      const list = byProduct.get(dto.produitId) ?? [];
      list.push(this.mapOffreDto(dto));
      byProduct.set(dto.produitId, list);
    }
    return products.map(p => {
      const lines = byProduct.get(p.id) ?? [];
      const best = Math.min(...lines.map(o => o.price));
      for (const line of lines) line.isBestPrice = line.price === best;
      return this.mapProduitDto(p, lines);
    });
  }

  loadCatalogFromBackend(): void {
    this.catalogLoad?.unsubscribe();
    this.isLoading.set(true);
    this.lastError.set(null);
    this.catalogLoad = forkJoin({
      products: this.ms2Api.getAllProducts(),
      offers: this.publishedOffers(),
    }).subscribe({
      next: ({ products, offers }) => {
        this.products.set(this.joinProducts(products, offers).filter(p => p.offers.length));
        this.isLoading.set(false);
        this.backendConnected.set(true);
      },
      error: err => {
        this.products.set([]);
        this.isLoading.set(false);
        this.backendConnected.set(false);
        this.lastError.set(this.ms2Api.formatErrorMessage(err));
      },
    });
  }

  fetchProductByIdFromBackend(id: string): Observable<Product> {
    return forkJoin({ product: this.ms2Api.getProductById(id), offers: this.publishedOffers() })
      .pipe(map(({ product, offers }) => this.joinProducts([product], offers)[0]));
  }

  loadFarmerDataFromBackend(): void {
    this.farmerLoad?.unsubscribe();
    this.farmerError.set('');
    const id = this.getActiveFarmerUuid();
    if (!id) return;
    this.farmerLoad = forkJoin({
      products: this.ms2Api.getAllProducts(),
      offers: this.ms2Api.getOffersByFarmer(id),
      harvests: this.ms2Api.getHarvestsByFarmer(id),
    }).subscribe({
      next: ({ products, offers, harvests }) => {
        this.farmerProducts.set(this.joinProducts(products, offers));
        const byId = new Map(products.map(p => [p.id, p]));
        this.harvests.set(harvests.map(h => this.mapRecolteDto(h, byId.get(h.produitId))));
      },
      error: err => this.farmerError.set(this.ms2Api.formatErrorMessage(err)),
    });
  }

  private persist<T>(request: Observable<T>): Observable<T> {
    return request.pipe(
      tap(() => this.loadFarmerDataFromBackend()),
      catchError(err => {
        this.loadFarmerDataFromBackend();
        return throwError(() => new Error(this.ms2Api.formatErrorMessage(err)));
      }),
    );
  }

  createProductApi(dto: ProduitCreationDTO, image?: File | null) {
    return this.persist(this.ms2Api.createProduct(dto, image)).pipe(map(p => this.mapProduitDto(p, [])));
  }

  updateProductApi(id: string, dto: ProduitCreationDTO) {
    return this.persist(this.ms2Api.updateProduct(id, dto));
  }

  deleteProductApi(id: string) { return this.persist(this.ms2Api.deleteProduct(id)); }

  createOfferApi(dto: OffreCreationDTO, publish: boolean) {
    return this.persist(this.ms2Api.createOffer(dto).pipe(
      switchMap(offer => publish ? this.ms2Api.publishOffer(offer.id) : of(offer)),
    ));
  }

  updateOfferApi(id: string, dto: OffreCreationDTO) { return this.persist(this.ms2Api.updateOffer(id, dto)); }
  publishOfferApi(id: string) { return this.persist(this.ms2Api.publishOffer(id)); }
  withdrawOfferApi(id: string) { return this.persist(this.ms2Api.withdrawOffer(id)); }
  archiveOfferApi(id: string) { return this.persist(this.ms2Api.archiveOffer(id)); }
  declareHarvestApi(dto: RecolteCreationDTO) { return this.persist(this.ms2Api.declareHarvest(dto)); }
  updateHarvestApi(id: string, dto: RecolteCreationDTO) { return this.persist(this.ms2Api.updateHarvest(id, dto)); }
  updateHarvestStatusApi(id: string, status: Ms2StatutRecolte) {
    return this.persist(this.ms2Api.updateHarvestStatus(id, status));
  }

  private ensureAuthenticatedFarmerProfile(id: string, name: string): void {
    this.farmers.update((list) => {
      if (list.some((f) => f.id === id)) {
        return list;
      }
      const profile: FarmerProfile = {
        id,
        name,
        farmName: `Exploitation ${name}`,
        avatar: DEFAULT_FARMER_AVATAR,
        location: 'Tunisie',
        region: 'Tunisie',
        phone: '',
        rating: 5.0,
        reviewsCount: 0,
        bio: 'Producteur connecté via AgriLink.',
        memberSince: '2026',
        certifications: ['Producteur Vérifié AgriLink'],
      };
      return [profile, ...list];
    });
  }

  private getFarmerInfo(farmerId: string): FarmerProfile {
    const found = this.farmers().find((f) => f.id === farmerId);
    if (found) {
      return found;
    }
    return {
      id: farmerId,
      name: `Producteur #${farmerId.slice(0, 8)}`,
      farmName: 'Ferme Partenaire AgriLink',
      avatar: DEFAULT_FARMER_AVATAR,
      location: 'Tunisie',
      region: 'Tunisie',
      phone: '',
      rating: 4.9,
      reviewsCount: 1,
      bio: '',
      memberSince: '2026',
      certifications: ['Circuit Court AgriLink'],
    };
  }

  private mapProduitDto(dto: ProduitReponseDTO, offers: FarmerOffer[]): Product {
    const category = toFrontCategory(dto.categorie);
    const imageUrl = dto.imageUrl || DEFAULT_PRODUCT_IMAGE;
    return {
      id: dto.id,
      ms2Category: dto.categorie,
      ownerId: dto.creeParAgriculteurId,
      name: dto.designation,
      frenchName: dto.designation,
      category,
      isBio: dto.categorie !== 'AUTRE',
      isNonTraite: true,
      unit: '(1 Kg)',
      image: imageUrl,
      gallery: [imageUrl],
      sku: `MS2-${dto.id.slice(0, 6).toUpperCase()}`,
      tags: [category.toUpperCase(), dto.categorie, 'MS2'],
      shortDescription: dto.description,
      fullDescription: dto.description,
      additionalInfo: {
        origin: 'Tunisie',
        conservation: 'Conserver dans un endroit frais et aéré',
        variety: dto.designation,
        packaging: 'Caisse fermière recyclable',
      },
      rating: 4.9,
      reviewsCount: offers.length,
      viewersCount: 1,
      soldLastHours: 0,
      offers,
    };
  }

  private mapOffreDto(dto: OffreReponseDTO): FarmerOffer {
    const farmer = this.getFarmerInfo(dto.agriculteurId);
    return {
      id: dto.id,
      ms2Status: dto.statut,
      farmerId: dto.agriculteurId,
      farmerName: farmer.name,
      farmName: farmer.farmName,
      farmerAvatar: farmer.avatar,
      location: farmer.location,
      region: farmer.region,
      distanceKm: 20,
      rating: farmer.rating,
      reviewsCount: farmer.reviewsCount,
      price: dto.prix,
      unit: 'Kg',
      minOrderQuantity: 1,
      availableStock: dto.quantite,
      harvestDate: dto.dateDisponibilite,
      certification: farmer.certifications[0] || 'Producteur AgriLink',
      deliveryTime: 'Livraison 24h - 48h',
      farmerNote: `Disponible à partir du ${dto.dateDisponibilite}`,
      isBestPrice: true,
      status: toFrontOfferStatus(dto.statut),
    };
  }

  private mapRecolteDto(
    dto: RecolteReponseDTO,
    produit?: ProduitReponseDTO
  ): Harvest {
    return {
      id: dto.id,
      ms2Status: dto.statut,
      farmerId: dto.agriculteurId,
      productId: dto.produitId,
      productName: produit?.designation || `Produit #${dto.produitId.slice(0, 8)}`,
      productImage: produit?.imageUrl || DEFAULT_PRODUCT_IMAGE,
      productCategory: produit?.categorie ?? 'AUTRE',
      parcelName: 'Parcelle AgriLink',
      harvestDate: dto.dateRecolte,
      quantity: dto.quantiteTotale,
      availableQuantity: dto.quantiteDisponible,
      availableDate: dto.dateDisponibilite,
      unit: 'Kg',
      qualityGrade: 'Standard MS2',
      method: 'Déclarée via MS2',
      status: toFrontHarvestStatus(dto.statut),
      notes: dto.description || undefined,
      syncedWithStock: dto.statut === 'DISPONIBLE' || dto.statut === 'PARTIELLEMENT_DISPONIBLE',
    };
  }

}
