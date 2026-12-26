import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CartService } from '../../services/cart.service';
import { switchMap, of, catchError } from 'rxjs';
import { ProductService } from '../../services/product.service';
import { SuiviRecolteService } from '../../services/suivi-recolte.service';
import { Product, FarmerOffer } from '../../models/product.model';
import { toMs2Categorie } from '../../models/ms2.model';

@Component({
  selector: 'app-product-details',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  templateUrl: './product-details.html',
  styleUrl: './product-details.css'
})
export class ProductDetails implements OnInit {
  private route = inject(ActivatedRoute);
  private productService = inject(ProductService);
  private suiviService = inject(SuiviRecolteService);

  private cart = inject(CartService);
  readonly loadError = signal('');
  readonly added = signal(false);
  readonly controlledProductIds = signal<Set<string>>(new Set());
  readonly controlledOfferKeys = signal<Set<string>>(new Set());
  product = signal<Product | null>(null);
  selectedImage = signal<string>('');
  selectedOffer = signal<FarmerOffer | null>(null);
  quantity = signal<number>(1);
  activeTab = signal<'description' | 'farmers' | 'additional' | 'reviews'>('farmers');
  addedToCartMessage = signal<string>('');
  isFavorite = signal<boolean>(false);

  relatedProducts = computed(() => {
    const current = this.product();
    return current ? this.productService.getRelatedProducts(current.id, 4) : [];
  });

  ngOnInit() {
    this.suiviService
      .getControlledProductIds()
      .pipe(catchError(() => of([] as string[])))
      .subscribe(ids => this.controlledProductIds.set(new Set(ids ?? [])));

    this.suiviService
      .getControlledOfferKeys()
      .pipe(catchError(() => of([] as string[])))
      .subscribe(keys => this.controlledOfferKeys.set(new Set(keys ?? [])));

    this.route.paramMap.pipe(
      switchMap(params => {
        this.product.set(null);
        this.selectedOffer.set(null);
        this.quantity.set(1);
        this.loadError.set('');
        this.addedToCartMessage.set('');
        const id = params.get('id') ?? '';
        return this.productService.isUuid(id)
          ? this.productService.fetchProductByIdFromBackend(id).pipe(catchError(() => of(null)))
          : of(null);
      }),
    ).subscribe(prod => {
      if (prod) this.applyProduct(prod);
      else this.loadError.set('Produit indisponible. Revenez au marché pour choisir une autre offre.');
      window.scrollTo({ top: 0, behavior: 'smooth' });
    });
  }

  private applyProduct(prod: Product) {
    this.product.set(prod);
    this.selectedImage.set(prod.image);
    if (prod.offers && prod.offers.length > 0) {
      const best = prod.offers.find(o => o.isBestPrice) || prod.offers[0];
      this.selectedOffer.set(best);
    }
  }

  isProductControlled(productId: string): boolean {
    return this.controlledProductIds().has(productId);
  }

  isOfferControlled(productId: string, farmerId: string): boolean {
    return this.controlledOfferKeys().has(`${productId}|${farmerId}`);
  }

  setImage(img: string) {
    this.selectedImage.set(img);
  }

  selectFarmerOffer(offer: FarmerOffer) {
    this.selectedOffer.set(offer);
    this.quantity.set(1);
    // Smooth visual feedback
    this.showMessage(`Offre sélectionnée : ${offer.farmerName} (${offer.farmName}) - ${offer.price.toFixed(3)} DT/${offer.unit}`);
  }

  incrementQty() {
    this.quantity.update(q => Math.min(this.selectedOffer()?.availableStock ?? 1,
      Number.isFinite(q) ? Math.round(q * 1000 + 1000) / 1000 : 1));
  }

  decrementQty() {
    this.quantity.update(q => q > 1 ? Math.round(q * 1000 - 1000) / 1000 : 1);
  }

  setTab(tab: 'description' | 'farmers' | 'additional' | 'reviews') {
    this.activeTab.set(tab);
  }

  toggleFavorite() {
    this.isFavorite.update(v => !v);
  }

  addToCart() {
    const offer = this.selectedOffer();
    const prod = this.product();
    if (!prod || !offer || offer.status !== 'Actif') {
      this.showMessage('Sélectionnez une offre publiée.');
      return;
    }
    try {
      this.cart.add({
        offerId: offer.id, productId: prod.id, farmerId: offer.farmerId,
        name: prod.name, category: toMs2Categorie(prod.category), imageUrl: prod.image,
        unitPrice: offer.price, availableQuantity: offer.availableStock,
      }, this.quantity());
      this.showMessage(`${prod.name} ajouté au panier.`, true);
    } catch (error) { this.showMessage((error as Error).message); }
  }

  private toastTimer?: ReturnType<typeof setTimeout>;
  private showMessage(msg: string, added = false) {
    clearTimeout(this.toastTimer);
    this.added.set(added);
    this.addedToCartMessage.set(msg);
    this.toastTimer = setTimeout(() => {
      this.addedToCartMessage.set('');
    }, 4000);
  }
}
