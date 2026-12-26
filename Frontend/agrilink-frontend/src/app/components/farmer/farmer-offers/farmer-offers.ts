import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ProductService } from '../../../services/product.service';
import { Product, FarmerOffer } from '../../../models/product.model';
import { FarmerHeader } from '../farmer-header/farmer-header';

@Component({
  selector: 'app-farmer-offers',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, FarmerHeader],
  templateUrl: './farmer-offers.html',
  styleUrl: './farmer-offers.css'
})
export class FarmerOffers {
  private productService = inject(ProductService);

  farmer = computed(() => this.productService.getCurrentFarmer());
  farmerOffers = computed(() => this.productService.getOffersByFarmer(this.farmer().id));

  // Filters
  searchTerm = signal<string>('');
  statusFilter = signal<string>('Tous');

  // Toast
  toastMessage = signal<string>('');

  // Modal State (Edit only)
  showModal = signal<boolean>(false);
  editingOfferId = signal<string | null>(null);
  editingProductId = signal<string | null>(null);

  // Offer fields
  offerPrice = signal<number>(2.5);
  offerOriginalPrice = signal<number | null>(null);
  offerStock = signal<number>(100);
  offerMinQty = signal<number>(1);
  offerHarvestDate = signal<string>('Récolté ce matin à l\'aube');
  offerDeliveryTime = signal<string>('Livraison en 24h');
  offerCertification = signal<string>('100% Bio Certifié Ecocert');
  offerFarmerNote = signal<string>('');
  offerStatus = signal<'Actif' | 'En rupture' | 'Brouillon'>('Actif');

  filteredOffers = computed(() => {
    const term = this.searchTerm().trim().toLowerCase();
    const stat = this.statusFilter();
    let list = this.farmerOffers();

    if (term) {
      list = list.filter(item =>
        item.product.name.toLowerCase().includes(term) ||
        item.offer.certification.toLowerCase().includes(term)
      );
    }

    if (stat !== 'Tous') {
      list = list.filter(item => (item.offer.status || 'Actif') === stat);
    }

    return list;
  });

  openEditModal(item: { product: Product; offer: FarmerOffer }) {
    this.editingOfferId.set(item.offer.id);
    this.editingProductId.set(item.product.id);
    this.offerPrice.set(item.offer.price);
    this.offerOriginalPrice.set(item.offer.originalPrice || null);
    this.offerStock.set(item.offer.availableStock);
    this.offerMinQty.set(item.offer.minOrderQuantity || 1);
    this.offerHarvestDate.set(item.offer.harvestDate);
    this.offerDeliveryTime.set(item.offer.deliveryTime);
    this.offerCertification.set(item.offer.certification);
    this.offerFarmerNote.set(item.offer.farmerNote);
    this.offerStatus.set(item.offer.status || 'Actif');
    this.showModal.set(true);
  }

  saveOffer() {
    const farmerUuid = this.productService.getActiveFarmerUuid();
    const todayIso = new Date().toISOString().split('T')[0];
    const dateDispo = /^\d{4}-\d{2}-\d{2}$/.test(this.offerHarvestDate())
      ? this.offerHarvestDate()
      : todayIso;

    const pId = this.editingProductId();
    const oId = this.editingOfferId();
    if (!pId || !oId) {
      return;
    }

    if (farmerUuid && this.productService.isUuid(oId)) {
      this.productService
        .updateOfferApi(oId, {
          produitId: pId,
          agriculteurId: farmerUuid,
          prix: this.offerPrice(),
          quantite: this.offerStock(),
          dateDisponibilite: dateDispo,
        })
        .subscribe({
          next: () => {
            this.showToast('✅ Offre mise à jour dans MS2 !');
            this.showModal.set(false);
          },
          error: (err: Error) => this.showToast(`❌ ${err.message}`),
        });
      return;
    }

    this.productService.updateOffer(pId, oId, {
      price: this.offerPrice(),
      originalPrice: this.offerOriginalPrice() || undefined,
      availableStock: this.offerStock(),
      minOrderQuantity: this.offerMinQty(),
      harvestDate: this.offerHarvestDate(),
      deliveryTime: this.offerDeliveryTime(),
      certification: this.offerCertification(),
      farmerNote: this.offerFarmerNote(),
      status: this.offerStatus()
    });
    this.showToast('✅ Offre mise à jour avec succès !');
    this.showModal.set(false);
  }

  deleteOffer(productId: string, offerId: string) {
    if (confirm('Voulez-vous retirer cette offre de la Marketplace ?')) {
      if (this.productService.getActiveFarmerUuid() && this.productService.isUuid(offerId)) {
        this.productService.withdrawOfferApi(productId, offerId).subscribe({
          next: () => this.showToast('Offre retirée de la Marketplace (MS2).'),
          error: (err: Error) => this.showToast(`❌ ${err.message}`),
        });
        return;
      }
      this.productService.deleteOffer(productId, offerId);
      this.showToast('Offre retirée de la Marketplace.');
    }
  }

  private showToast(msg: string) {
    this.toastMessage.set(msg);
    setTimeout(() => this.toastMessage.set(''), 4500);
  }
}
