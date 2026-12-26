import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { of, switchMap } from 'rxjs';
import { ProductService } from '../../../services/product.service';
import { Product, FarmerOffer, Harvest } from '../../../models/product.model';
import { toMs2Categorie } from '../../../models/ms2.model';
import { FarmerHeader } from '../farmer-header/farmer-header';

@Component({
  selector: 'app-farmer-create-product',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, FarmerHeader],
  templateUrl: './farmer-create-product.html',
  styleUrl: './farmer-create-product.css'
})
export class FarmerCreateProduct {
  private productService = inject(ProductService);
  private router = inject(Router);

  farmer = computed(() => this.productService.getCurrentFarmer());

  toastMessage = signal<string>('');
  isSubmitting = signal<boolean>(false);
  selectedImageFile = signal<File | null>(null);
  imagePreviewUrl = signal<string | null>(null);

  // Selection mode: existing catalog product vs new product
  mode = signal<'existing' | 'new'>('existing');
  productSearch = signal<string>('');
  selectedProductId = signal<string>('');

  existingProducts = computed(() => this.productService.getProducts());
  filteredProducts = computed(() => {
    const normalize = (value: string) =>
      value
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .toLowerCase();

    const q = normalize(this.productSearch().trim());
    const list = this.existingProducts();
    if (!q) return list;
    return list.filter(
      (p) =>
        normalize(p.name).includes(q) ||
        normalize(p.frenchName).includes(q)
    );
  });
  selectedProduct = computed(() =>
    this.existingProducts().find((p) => p.id === this.selectedProductId()) || null
  );

  // Detect duplicate product name (case-insensitive)
  duplicateProduct = computed(() => {
    const name = this.prodName().trim().toLowerCase();
    if (!name) return null;
    return (
      this.existingProducts().find(
        (p) =>
          p.name.trim().toLowerCase() === name ||
          p.frenchName.trim().toLowerCase() === name
      ) || null
    );
  });

  // Product Fields
  prodName = signal<string>('');
  prodCategory = signal<'Fruits' | 'Legumes' | 'Herbes' | 'Epicerie'>('Fruits');
  prodVariety = signal<string>('');
  prodUnit = signal<string>('Kg');
  prodImage = signal<string>('https://images.unsplash.com/photo-1547514701-42782101795e?w=600&q=80');
  prodIsBio = signal<boolean>(true);
  prodIsNonTraite = signal<boolean>(true);
  prodOrigin = signal<string>('');
  prodConservation = signal<string>('Conserver dans un endroit frais et aéré');
  prodDesc = signal<string>('');

  // Assignment Toggles (an offer is always mandatory)
  attachOffer = signal<boolean>(true);
  attachHarvest = signal<boolean>(true);

  // Offer Fields
  offerPrice = signal<number>(2.8);
  offerOriginalPrice = signal<number | null>(null);
  offerStock = signal<number>(150);
  offerMinQty = signal<number>(1);
  offerHarvestDate = signal<string>('Récolté ce matin à l\'aube');
  offerDeliveryTime = signal<string>('Livraison en 24h');
  offerCertification = signal<string>('100% Bio Certifié Ecocert');
  offerFarmerNote = signal<string>('');

  // Harvest Fields
  harvestParcel = signal<string>('Verger Sud - Parcelle des Terres Fertiles');
  harvestDate = signal<string>(new Date().toISOString().split('T')[0]);
  harvestQty = signal<number>(300);
  harvestGrade = signal<string>('Extra - Premier Choix');
  harvestMethod = signal<string>('Cueillette manuelle sélective');
  harvestStatus = signal<'Planifiée' | 'En cours' | 'Récoltée' | 'Commercialisée'>('Récoltée');
  harvestNotes = signal<string>('');

  constructor() {
    this.prodOrigin.set(this.farmer().location);
    this.offerFarmerNote.set(
      `Produit cultivé avec fierté à ${this.farmer().location} par ${this.farmer().farmName}. Fraîcheur garantie.`
    );
  }

  onImageUrlInput(url: string) {
    this.prodImage.set(url);
    this.revokePreviewUrl();
    this.selectedImageFile.set(null);
  }

  onImageFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.selectedImageFile.set(file);
    this.revokePreviewUrl();
    if (file) {
      this.imagePreviewUrl.set(URL.createObjectURL(file));
    }
  }

  private revokePreviewUrl() {
    const prev = this.imagePreviewUrl();
    if (prev && prev.startsWith('blob:')) {
      URL.revokeObjectURL(prev);
    }
    this.imagePreviewUrl.set(null);
  }

  setMode(mode: 'existing' | 'new') {
    this.mode.set(mode);
    // An offer is always required
    this.attachOffer.set(true);
    this.toastMessage.set('');
  }

  selectExistingProduct(product: Product) {
    this.selectedProductId.set(product.id);
    const cleanedUnit = product.unit.replace(/[()]/g, '').trim();
    if (cleanedUnit) {
      this.prodUnit.set(cleanedUnit);
    }
    this.mode.set('existing');
  }

  useDuplicateProduct() {
    const dup = this.duplicateProduct();
    if (dup) {
      this.selectExistingProduct(dup);
    }
  }

  submitProduct() {
    // 1. Offer is always mandatory
    if (this.offerPrice() === null || this.offerPrice() <= 0) {
      this.toastMessage.set('❌ Veuillez renseigner un prix de vente valide (strictement positif).');
      return;
    }
    if (this.offerStock() === null || this.offerStock() <= 0) {
      this.toastMessage.set('❌ Veuillez renseigner un stock initial disponible (strictement positif).');
      return;
    }

    // 2. Validate product selection or new product fields
    const isExistingMode = this.mode() === 'existing';
    if (isExistingMode) {
      if (!this.selectedProduct()) {
        this.toastMessage.set(
          '❌ Veuillez sélectionner un produit existant ou choisir "Nouveau produit + Offre".'
        );
        return;
      }
    } else {
      if (!this.prodName().trim()) {
        this.toastMessage.set('❌ Veuillez renseigner le nom du nouveau produit.');
        return;
      }
      const duplicate = this.duplicateProduct();
      if (duplicate) {
        this.toastMessage.set(
          `❌ Le produit "${duplicate.name}" existe déjà. Sélectionnez-le dans le catalogue pour créer votre offre.`
        );
        return;
      }
    }

    const farmerUuid = this.productService.getActiveFarmerUuid();
    if (farmerUuid) {
      this.isSubmitting.set(true);
      const todayIso = new Date().toISOString().split('T')[0];
      const dateRecolte = /^\d{4}-\d{2}-\d{2}$/.test(this.harvestDate())
        ? this.harvestDate()
        : todayIso;

      const targetProduct$ = isExistingMode
        ? of(this.selectedProduct()!)
        : this.productService.createProductApi(
            {
              designation: this.prodName().trim(),
              description:
                this.prodDesc().trim() ||
                `Produit frais et authentique issu du terroir de ${this.farmer().location}.`,
              categorie: toMs2Categorie(this.prodCategory()),
              creeParAgriculteurId: farmerUuid,
            },
            this.selectedImageFile()
          );

      targetProduct$
        .pipe(
          switchMap((targetProd) =>
            this.productService
              .declareHarvestApi({
                produitId: targetProd.id,
                agriculteurId: farmerUuid,
                quantiteTotale: this.attachHarvest()
                  ? this.harvestQty()
                  : this.offerStock(),
                dateRecolte,
                dateDisponibilite: dateRecolte,
                description:
                  this.harvestNotes() ||
                  this.harvestParcel() ||
                  'Récolte déclarée à la création de l\'offre',
              })
              .pipe(
                switchMap(() =>
                  this.productService.createOfferApi(
                    {
                      produitId: targetProd.id,
                      agriculteurId: farmerUuid,
                      prix: this.offerPrice(),
                      quantite: this.offerStock(),
                      dateDisponibilite: todayIso,
                    },
                    true
                  )
                ),
                switchMap(() => of(targetProd))
              )
          )
        )
        .subscribe({
          next: (targetProd) => {
            this.isSubmitting.set(false);
            this.toastMessage.set(
              isExistingMode
                ? `🎉 Offre publiée avec succès sur "${targetProd.name}" !`
                : `🎉 Produit "${targetProd.name}" créé et offre publiée avec succès !`
            );
            setTimeout(() => {
              this.router.navigate(['/espace-agriculteur/offres']);
            }, 1000);
          },
          error: (err: Error) => {
            this.isSubmitting.set(false);
            this.toastMessage.set(`❌ ${err.message}`);
          },
        });
      return;
    }

    const farmer = this.farmer();
    let targetProduct: Product;

    if (isExistingMode) {
      targetProduct = this.selectedProduct()!;
    } else {
      const productId = 'prod-' + Date.now();
      targetProduct = {
        id: productId,
        name: this.prodName().trim(),
        frenchName: this.prodName().trim(),
        category: this.prodCategory(),
        isBio: this.prodIsBio(),
        isNonTraite: this.prodIsNonTraite(),
        unit: this.prodUnit().startsWith('(') ? this.prodUnit() : `(${this.prodUnit()})`,
        image: this.prodImage(),
        gallery: [this.prodImage()],
        sku: 'AGRI-' + Math.floor(1000 + Math.random() * 9000),
        tags: [this.prodCategory().toUpperCase(), 'TERROIR', 'NOUVEAU'],
        shortDescription:
          this.prodDesc() || `Produit frais et authentique issu du terroir de ${farmer.location}.`,
        fullDescription:
          this.prodDesc() || `Produit frais et authentique issu du terroir de ${farmer.location}.`,
        additionalInfo: {
          origin: this.prodOrigin() || farmer.location,
          conservation: this.prodConservation() || 'À conserver au frais',
          variety: this.prodVariety() || this.prodName(),
          packaging: 'Caisse fermière recyclable',
        },
        rating: 5.0,
        reviewsCount: 1,
        viewersCount: 3,
        soldLastHours: 0,
        offers: [],
      };
    }

    const newOffer: FarmerOffer = {
      id: 'off-' + Date.now(),
      farmerId: farmer.id,
      farmerName: farmer.name,
      farmName: farmer.farmName,
      farmerAvatar: farmer.avatar,
      location: farmer.location,
      region: farmer.region,
      distanceKm: 22,
      rating: farmer.rating,
      reviewsCount: farmer.reviewsCount,
      price: this.offerPrice(),
      originalPrice: this.offerOriginalPrice() || undefined,
      unit: this.prodUnit().replace(/[()]/g, '').trim(),
      minOrderQuantity: this.offerMinQty(),
      availableStock: this.offerStock(),
      harvestDate: this.offerHarvestDate(),
      certification: this.offerCertification(),
      deliveryTime: this.offerDeliveryTime(),
      farmerNote: this.offerFarmerNote(),
      isBestPrice: true,
      status: 'Actif',
    };

    if (isExistingMode) {
      this.productService.addOfferToProduct(targetProduct.id, newOffer);
    } else {
      targetProduct.offers.push(newOffer);
      this.productService.addProduct(targetProduct);
    }

    if (this.attachHarvest()) {
      const harvestId = 'harv-' + Date.now();
      const newHarvest: Harvest = {
        id: harvestId,
        farmerId: farmer.id,
        productId: targetProduct.id,
        productName: targetProduct.name,
        productImage: targetProduct.image,
        productCategory: targetProduct.category,
        parcelName: this.harvestParcel(),
        harvestDate: this.harvestDate(),
        quantity: this.harvestQty(),
        unit: targetProduct.unit.replace(/[()]/g, '').trim(),
        qualityGrade: this.harvestGrade(),
        method: this.harvestMethod(),
        status: this.harvestStatus(),
        notes: this.harvestNotes(),
        syncedWithStock: true,
      };
      this.productService.addHarvest(newHarvest);
    }

    this.toastMessage.set(
      isExistingMode
        ? `🎉 Offre ajoutée au produit "${targetProduct.name}" avec succès !`
        : `🎉 Produit "${targetProduct.name}" créé avec son offre !`
    );
    setTimeout(() => {
      this.router.navigate(['/espace-agriculteur/offres']);
    }, 1200);
  }
}
