import { Injectable, effect, inject, signal } from '@angular/core';
import { Observable, catchError, forkJoin, map, of, switchMap, tap, throwError } from 'rxjs';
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

  // Current active farmer profile (default: Haj Moncef Jouini, overridden by authenticated user UUID)
  private currentFarmerId = signal<string>('far-10');

  constructor() {
    effect(() => {
      const session = this.authService.session();
      if (session?.keycloakId && UUID_REGEX.test(session.keycloakId)) {
        this.ensureAuthenticatedFarmerProfile(
          session.keycloakId,
          session.fullName || session.username || 'Agriculteur AgriLink'
        );
        this.currentFarmerId.set(session.keycloakId);
        this.loadFarmerDataFromBackend(session.keycloakId);
      }
    });
    this.loadCatalogFromBackend();
  }

  private farmers = signal<FarmerProfile[]>([
    {
      id: 'far-10',
      name: 'Haj Moncef Jouini',
      farmName: 'Ferme Les Orangers Royaux',
      avatar: 'https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?w=120&q=80',
      location: 'Menzel Bouzelfa, Nabeul',
      region: 'Nabeul',
      phone: '+216 72 200 450',
      rating: 5.0,
      reviewsCount: 94,
      bio: 'Producteur passionné d\'agrumes traditionnels depuis 4 décennies au cœur du Cap Bon. Nous pratiquons une agriculture respectueuse de l\'eau et du sol tunisien.',
      memberSince: 'Mars 2023',
      certifications: ['Reine de Tunisie Terroir', 'Zéro Résidu Chimique', 'Cueillette Solaire']
    },
    {
      id: 'far-1',
      name: 'Mabrouk El Falah',
      farmName: 'Domaine Vert du Cap Bon',
      avatar: 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=120&q=80',
      location: 'Soliman, Nabeul',
      region: 'Nabeul',
      phone: '+216 72 350 120',
      rating: 4.9,
      reviewsCount: 42,
      bio: 'Pionnier de la culture de l\'avocat et des fruits sains sans aucun pesticide post-récolte.',
      memberSince: 'Janvier 2024',
      certifications: ['Non Traité & Raisonné', 'Circuit Court Vérifié']
    },
    {
      id: 'far-15',
      name: 'Mondher Zannad',
      farmName: 'Huilerie Artisanale Zannad',
      avatar: 'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=120&q=80',
      location: 'Zaghouan',
      region: 'Zaghouan',
      phone: '+216 72 400 890',
      rating: 5.0,
      reviewsCount: 88,
      bio: 'Producteur d\'huile d\'olive extra vierge médaillée d\'or, pressée à froid au pied de la montagne de Zaghouan.',
      memberSince: 'Février 2023',
      certifications: ['Médaille d\'Or Terroir', 'Pressage à Froid']
    }
  ]);

  // Harvests signal (hydrated from MS2)
  private harvests = signal<Harvest[]>([]);
  // Products signal (hydrated from MS2)
  private products = signal<Product[]>([]);

  getProducts(): Product[] {
    return this.products();
  }

  getProductById(id: string): Product | undefined {
    return this.products().find(p => p.id === id);
  }

  getProductsByCategory(category: string): Product[] {
    if (!category || category === 'Tous' || category === 'Tous les produits') {
      return this.products();
    }
    return this.products().filter(p => p.category.toLowerCase() === category.toLowerCase());
  }

  getRelatedProducts(currentId: string, limit = 4): Product[] {
    return this.products().filter(p => p.id !== currentId).slice(0, limit);
  }

  // --- Farmer Profiles ---
  getCurrentFarmer(): FarmerProfile {
    const found = this.farmers().find(f => f.id === this.currentFarmerId());
    return found || this.farmers()[0];
  }

  getFarmers(): FarmerProfile[] {
    return this.farmers();
  }

  setCurrentFarmer(farmerId: string): void {
    this.currentFarmerId.set(farmerId);
  }

  // --- Farmer Offers ---
  getOffersByFarmer(farmerId: string): { product: Product; offer: FarmerOffer }[] {
    const result: { product: Product; offer: FarmerOffer }[] = [];
    for (const prod of this.products()) {
      for (const off of prod.offers) {
        if (off.farmerId === farmerId) {
          result.push({ product: prod, offer: off });
        }
      }
    }
    return result;
  }

  // Add a new product to catalogue
  addProduct(newProduct: Product): Product {
    this.products.update(list => [newProduct, ...list]);
    return newProduct;
  }

  // Add offer to an existing product
  addOfferToProduct(productId: string, offer: FarmerOffer): boolean {
    let success = false;
    this.products.update(list =>
      list.map(prod => {
        if (prod.id === productId) {
          success = true;
          return {
            ...prod,
            offers: [offer, ...prod.offers]
          };
        }
        return prod;
      })
    );
    return success;
  }

  // Update an existing offer
  updateOffer(productId: string, offerId: string, updatedOffer: Partial<FarmerOffer>): boolean {
    let success = false;
    this.products.update(list =>
      list.map(prod => {
        if (prod.id === productId) {
          const updatedOffers = prod.offers.map(off => {
            if (off.id === offerId) {
              success = true;
              return { ...off, ...updatedOffer };
            }
            return off;
          });
          return { ...prod, offers: updatedOffers };
        }
        return prod;
      })
    );
    return success;
  }

  // Delete an offer
  deleteOffer(productId: string, offerId: string): boolean {
    let success = false;
    this.products.update(list =>
      list.map(prod => {
        if (prod.id === productId) {
          success = true;
          return {
            ...prod,
            offers: prod.offers.filter(off => off.id !== offerId)
          };
        }
        return prod;
      })
    );
    return success;
  }

  // Atomic creation of a new product AND its offer
  createProductWithOffer(
    productData: {
      name: string;
      category: 'Fruits' | 'Legumes' | 'Herbes' | 'Epicerie';
      unit: string;
      image: string;
      isBio: boolean;
      isNonTraite: boolean;
      shortDescription: string;
      origin?: string;
    },
    offerData: {
      price: number;
      originalPrice?: number;
      availableStock: number;
      minOrderQuantity?: number;
      harvestDate: string;
      certification?: string;
      deliveryTime?: string;
      farmerNote?: string;
    }
  ): { product: Product; offer: FarmerOffer } {
    const farmer = this.getCurrentFarmer();
    const productId = 'prod-' + Date.now();
    const offerId = 'off-' + Date.now();

    const offer: FarmerOffer = {
      id: offerId,
      farmerId: farmer.id,
      farmerName: farmer.name,
      farmName: farmer.farmName,
      farmerAvatar: farmer.avatar,
      location: farmer.location,
      region: farmer.region,
      distanceKm: 25,
      rating: farmer.rating,
      reviewsCount: farmer.reviewsCount,
      price: offerData.price,
      originalPrice: offerData.originalPrice,
      unit: productData.unit.replace(/[()]/g, '').trim() || 'Kg',
      minOrderQuantity: offerData.minOrderQuantity || 1,
      availableStock: offerData.availableStock,
      harvestDate: offerData.harvestDate || 'Récolté ce matin',
      certification: offerData.certification || (productData.isBio ? '100% Bio Certifié' : 'Agriculture Raisonnée'),
      deliveryTime: offerData.deliveryTime || 'Livraison en 24h',
      farmerNote: offerData.farmerNote || `Cultivé avec soin à ${farmer.location} par ${farmer.farmName}.`,
      isBestPrice: true,
      status: 'Actif'
    };

    const newProduct: Product = {
      id: productId,
      name: productData.name,
      frenchName: productData.name,
      category: productData.category,
      isBio: productData.isBio,
      isNonTraite: productData.isNonTraite,
      unit: productData.unit.startsWith('(') ? productData.unit : `(${productData.unit})`,
      image: productData.image || 'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=600&q=80',
      gallery: [productData.image || 'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=600&q=80'],
      sku: 'AGRI-' + Math.floor(1000 + Math.random() * 9000),
      tags: [productData.category.toUpperCase(), 'FRAIS', 'TERROIR'],
      shortDescription: productData.shortDescription || 'Produit frais récolté directement sur les parcelles de notre terroir.',
      fullDescription: productData.shortDescription || 'Produit frais récolté directement sur les parcelles de notre terroir.',
      additionalInfo: {
        origin: productData.origin || farmer.location,
        conservation: 'Conserver dans un endroit frais et aéré',
        variety: productData.name,
        packaging: 'Caissette aérée recyclable'
      },
      rating: 5.0,
      reviewsCount: 1,
      viewersCount: 5,
      soldLastHours: 1,
      offers: [offer]
    };

    this.addProduct(newProduct);
    return { product: newProduct, offer };
  }

  // --- Harvests Management ---
  getHarvestsByFarmer(farmerId: string): Harvest[] {
    return this.harvests().filter(h => h.farmerId === farmerId);
  }

  getAllHarvests(): Harvest[] {
    return this.harvests();
  }

  addHarvest(harvest: Harvest): void {
    this.harvests.update(list => [harvest, ...list]);
  }

  updateHarvest(harvestId: string, updated: Partial<Harvest>): boolean {
    let success = false;
    this.harvests.update(list =>
      list.map(h => {
        if (h.id === harvestId) {
          success = true;
          return { ...h, ...updated };
        }
        return h;
      })
    );
    return success;
  }

  deleteHarvest(harvestId: string): boolean {
    let success = false;
    this.harvests.update(list => {
      const filtered = list.filter(h => h.id !== harvestId);
      if (filtered.length !== list.length) success = true;
      return filtered;
    });
    return success;
  }

  // Create product with harvest
  createProductWithHarvest(
    productData: {
      name: string;
      category: 'Fruits' | 'Legumes' | 'Herbes' | 'Epicerie';
      unit: string;
      image: string;
      isBio: boolean;
      isNonTraite: boolean;
      shortDescription: string;
      origin?: string;
    },
    harvestData: {
      parcelName: string;
      harvestDate: string;
      quantity: number;
      qualityGrade: string;
      method: string;
      status: 'Planifiée' | 'En cours' | 'Récoltée' | 'Commercialisée';
      notes?: string;
    }
  ): { product: Product; harvest: Harvest } {
    const farmer = this.getCurrentFarmer();
    const productId = 'prod-' + Date.now();
    const harvestId = 'harv-' + Date.now();

    const newProduct: Product = {
      id: productId,
      name: productData.name,
      frenchName: productData.name,
      category: productData.category,
      isBio: productData.isBio,
      isNonTraite: productData.isNonTraite,
      unit: productData.unit.startsWith('(') ? productData.unit : `(${productData.unit})`,
      image: productData.image || 'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=600&q=80',
      gallery: [productData.image || 'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=600&q=80'],
      sku: 'AGRI-' + Math.floor(1000 + Math.random() * 9000),
      tags: [productData.category.toUpperCase(), 'RÉCOLTE', 'TERROIR'],
      shortDescription: productData.shortDescription || 'Produit frais récolté sur nos parcelles.',
      fullDescription: productData.shortDescription || 'Produit frais récolté sur nos parcelles.',
      additionalInfo: {
        origin: productData.origin || farmer.location,
        conservation: 'Conserver dans un endroit frais et aéré',
        variety: productData.name,
        packaging: 'Caisse fermière recyclable'
      },
      rating: 5.0,
      reviewsCount: 0,
      viewersCount: 2,
      soldLastHours: 0,
      offers: []
    };

    const harvest: Harvest = {
      id: harvestId,
      farmerId: farmer.id,
      productId: newProduct.id,
      productName: newProduct.name,
      productImage: newProduct.image,
      productCategory: newProduct.category,
      parcelName: harvestData.parcelName,
      harvestDate: harvestData.harvestDate,
      quantity: harvestData.quantity,
      unit: productData.unit.replace(/[()]/g, '').trim() || 'Kg',
      qualityGrade: harvestData.qualityGrade,
      method: harvestData.method,
      status: harvestData.status,
      notes: harvestData.notes,
      syncedWithStock: false
    };

    this.addProduct(newProduct);
    this.addHarvest(harvest);
    return { product: newProduct, harvest };
  }

  // =====================================================================
  // MS2 (agricultural-management-service) LIVE INTEGRATION
  // =====================================================================

  isUuid(value: string | null | undefined): boolean {
    return !!value && UUID_REGEX.test(value);
  }

  getActiveFarmerUuid(): string | null {
    const id = this.currentFarmerId();
    if (this.isUuid(id)) {
      return id;
    }
    const keycloakId = this.authService.session()?.keycloakId;
    return this.isUuid(keycloakId) ? keycloakId! : null;
  }

  loadCatalogFromBackend(): void {
    this.isLoading.set(true);
    this.lastError.set(null);

    forkJoin({
      produits: this.ms2Api.getAllProducts(),
      marketplacePage: this.ms2Api
        .getMarketplaceOffers({ page: 0, size: 100 })
        .pipe(catchError(() => of({ content: [] as OffreReponseDTO[], totalElements: 0, totalPages: 0, number: 0, size: 100 }))),
    }).subscribe({
      next: ({ produits, marketplacePage }) => {
        this.backendConnected.set(true);
        this.isLoading.set(false);
        const offersByProduct = new Map<string, FarmerOffer[]>();
        for (const dto of marketplacePage.content) {
          const mapped = this.mapOffreDto(dto);
          const arr = offersByProduct.get(dto.produitId) ?? [];
          arr.push(mapped);
          offersByProduct.set(dto.produitId, arr);
        }
        const mappedProducts = produits.map((p) =>
          this.mapProduitDto(p, offersByProduct.get(p.id) ?? [])
        );
        this.products.set(mappedProducts);
      },
      error: (err) => {
        this.isLoading.set(false);
        this.backendConnected.set(false);
        this.lastError.set(this.ms2Api.formatErrorMessage(err));
      },
    });
  }

  loadFarmerDataFromBackend(farmerId?: string): void {
    const targetId = farmerId || this.getActiveFarmerUuid();
    if (!targetId) {
      return;
    }

    forkJoin({
      offers: this.ms2Api.getOffersByFarmer(targetId).pipe(catchError(() => of([] as OffreReponseDTO[]))),
      harvests: this.ms2Api.getHarvestsByFarmer(targetId).pipe(catchError(() => of([] as RecolteReponseDTO[]))),
      produits: this.ms2Api.getAllProducts().pipe(catchError(() => of([] as ProduitReponseDTO[]))),
    }).subscribe({
      next: ({ offers, harvests, produits }) => {
        this.backendConnected.set(true);

        const productMap = new Map<string, ProduitReponseDTO>();
        for (const p of produits) {
          productMap.set(p.id, p);
        }

        // Merge farmer offers into products signal
        const farmerOffersByProduct = new Map<string, FarmerOffer[]>();
        for (const o of offers) {
          const mapped = this.mapOffreDto(o);
          const arr = farmerOffersByProduct.get(o.produitId) ?? [];
          arr.push(mapped);
          farmerOffersByProduct.set(o.produitId, arr);
        }

        if (produits.length > 0) {
          this.products.update((current) => {
            const existingMap = new Map(current.map((c) => [c.id, c]));
            return produits.map((p) => {
              const prevOffers = existingMap.get(p.id)?.offers ?? [];
              const otherFarmerOffers = prevOffers.filter((o) => o.farmerId !== targetId);
              const myOffers = farmerOffersByProduct.get(p.id) ?? [];
              return this.mapProduitDto(p, [...myOffers, ...otherFarmerOffers]);
            });
          });
        }

        // Map harvests
        const mappedHarvests = harvests.map((h) =>
          this.mapRecolteDto(h, productMap.get(h.produitId))
        );
        this.harvests.set(mappedHarvests);
      },
    });
  }

  fetchProductByIdFromBackend(id: string): Observable<Product> {
    return forkJoin({
      produit: this.ms2Api.getProductById(id),
      offers: this.ms2Api
        .getMarketplaceOffers({ page: 0, size: 100 })
        .pipe(catchError(() => of({ content: [] as OffreReponseDTO[] }))),
    }).pipe(
      map(({ produit, offers }) => {
        const prodOffers = offers.content
          .filter((o) => o.produitId === produit.id)
          .map((o) => this.mapOffreDto(o));
        const mapped = this.mapProduitDto(produit, prodOffers);
        this.products.update((list) => {
          const idx = list.findIndex((p) => p.id === mapped.id);
          if (idx >= 0) {
            const copy = [...list];
            copy[idx] = mapped;
            return copy;
          }
          return [mapped, ...list];
        });
        return mapped;
      })
    );
  }

  createProductApi(
    dto: ProduitCreationDTO,
    imageFile?: File | null
  ): Observable<Product> {
    return this.ms2Api.createProduct(dto, imageFile).pipe(
      map((res) => this.mapProduitDto(res, [])),
      tap((mapped) => {
        this.backendConnected.set(true);
        this.products.update((list) => [mapped, ...list]);
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  createOfferApi(
    dto: OffreCreationDTO,
    autoPublish = true
  ): Observable<FarmerOffer> {
    return this.ms2Api.createOffer(dto).pipe(
      switchMap((created) =>
        autoPublish ? this.ms2Api.publishOffer(created.id) : of(created)
      ),
      map((res) => this.mapOffreDto(res)),
      tap((mappedOffer) => {
        this.backendConnected.set(true);
        this.products.update((list) =>
          list.map((prod) =>
            prod.id === dto.produitId
              ? { ...prod, offers: [mappedOffer, ...prod.offers] }
              : prod
          )
        );
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  updateOfferApi(offerId: string, dto: OffreCreationDTO): Observable<FarmerOffer> {
    return this.ms2Api.updateOffer(offerId, dto).pipe(
      map((res) => this.mapOffreDto(res)),
      tap((mappedOffer) => {
        this.products.update((list) =>
          list.map((prod) =>
            prod.id === dto.produitId
              ? {
                  ...prod,
                  offers: prod.offers.map((o) => (o.id === offerId ? mappedOffer : o)),
                }
              : prod
          )
        );
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  publishOfferApi(productId: string, offerId: string): Observable<FarmerOffer> {
    return this.ms2Api.publishOffer(offerId).pipe(
      map((res) => this.mapOffreDto(res)),
      tap((mapped) => this.replaceOfferInProduct(productId, offerId, mapped)),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  withdrawOfferApi(productId: string, offerId: string): Observable<FarmerOffer> {
    return this.ms2Api.withdrawOffer(offerId).pipe(
      map((res) => this.mapOffreDto(res)),
      tap((mapped) => this.replaceOfferInProduct(productId, offerId, mapped)),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  archiveOfferApi(productId: string, offerId: string): Observable<FarmerOffer> {
    return this.ms2Api.archiveOffer(offerId).pipe(
      map((res) => this.mapOffreDto(res)),
      tap((mapped) => this.replaceOfferInProduct(productId, offerId, mapped)),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  declareHarvestApi(dto: RecolteCreationDTO): Observable<Harvest> {
    return this.ms2Api.declareHarvest(dto).pipe(
      map((res) => {
        const prod = this.getProductById(res.produitId);
        return this.mapRecolteDtoFromFrontProduct(res, prod);
      }),
      tap((mapped) => {
        this.backendConnected.set(true);
        this.harvests.update((list) => [mapped, ...list]);
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  updateHarvestApi(harvestId: string, dto: RecolteCreationDTO): Observable<Harvest> {
    return this.ms2Api.updateHarvest(harvestId, dto).pipe(
      map((res) => {
        const prod = this.getProductById(res.produitId);
        return this.mapRecolteDtoFromFrontProduct(res, prod);
      }),
      tap((mapped) => {
        this.harvests.update((list) =>
          list.map((h) => (h.id === harvestId ? mapped : h))
        );
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  updateHarvestStatusApi(
    harvestId: string,
    statut: Ms2StatutRecolte
  ): Observable<Harvest> {
    return this.ms2Api.updateHarvestStatus(harvestId, statut).pipe(
      map((res) => {
        const prod = this.getProductById(res.produitId);
        return this.mapRecolteDtoFromFrontProduct(res, prod);
      }),
      tap((mapped) => {
        this.harvests.update((list) =>
          list.map((h) => (h.id === harvestId ? mapped : h))
        );
      }),
      catchError((err) => throwError(() => new Error(this.ms2Api.formatErrorMessage(err))))
    );
  }

  private replaceOfferInProduct(
    productId: string,
    offerId: string,
    mapped: FarmerOffer
  ): void {
    this.products.update((list) =>
      list.map((prod) =>
        prod.id === productId
          ? {
              ...prod,
              offers: prod.offers.map((o) => (o.id === offerId ? mapped : o)),
            }
          : prod
      )
    );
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
      farmerId: dto.agriculteurId,
      productId: dto.produitId,
      productName: produit?.designation || `Produit #${dto.produitId.slice(0, 8)}`,
      productImage: produit?.imageUrl || DEFAULT_PRODUCT_IMAGE,
      productCategory: produit ? toFrontCategory(produit.categorie) : 'Fruits',
      parcelName: 'Parcelle AgriLink',
      harvestDate: dto.dateRecolte,
      quantity: dto.quantiteDisponible ?? dto.quantiteTotale,
      unit: 'Kg',
      qualityGrade: 'Standard MS2',
      method: 'Déclarée via MS2',
      status: toFrontHarvestStatus(dto.statut),
      notes: dto.description || undefined,
      syncedWithStock: dto.statut === 'DISPONIBLE' || dto.statut === 'PARTIELLEMENT_DISPONIBLE',
    };
  }

  private mapRecolteDtoFromFrontProduct(
    dto: RecolteReponseDTO,
    produit?: Product
  ): Harvest {
    return {
      id: dto.id,
      farmerId: dto.agriculteurId,
      productId: dto.produitId,
      productName: produit?.name || `Produit #${dto.produitId.slice(0, 8)}`,
      productImage: produit?.image || DEFAULT_PRODUCT_IMAGE,
      productCategory: produit?.category || 'Fruits',
      parcelName: 'Parcelle AgriLink',
      harvestDate: dto.dateRecolte,
      quantity: dto.quantiteDisponible ?? dto.quantiteTotale,
      unit: 'Kg',
      qualityGrade: 'Standard MS2',
      method: 'Déclarée via MS2',
      status: toFrontHarvestStatus(dto.statut),
      notes: dto.description || undefined,
      syncedWithStock: dto.statut === 'DISPONIBLE' || dto.statut === 'PARTIELLEMENT_DISPONIBLE',
    };
  }
}
