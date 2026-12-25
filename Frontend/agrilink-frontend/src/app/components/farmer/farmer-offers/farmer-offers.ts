import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { finalize, Observable } from 'rxjs';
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
  allProducts = computed(() => this.productService.getFarmerProducts());
  farmerOffers = computed(() => this.productService.getOffersByFarmer(this.farmer().id));

  // Filters
  searchTerm = signal<string>('');
  statusFilter = signal<string>('Tous');

  // Toast
  toastMessage = signal<string>('');

  // Modal State
  showModal = signal<boolean>(false);
  modalMode = signal<'create' | 'edit'>('create');
  editingOfferId = signal<string | null>(null);

  readonly busy = signal(false);
  selectedProductId = '';
  price = 5;
  stock = 1;
  date = '';
  publish = true;
  readonly statuses = { BROUILLON: 'Brouillon', PUBLIEE: 'Publiée', RETIREE: 'Retirée', ARCHIVEE: 'Archivée', SUSPENDUE: 'Suspendue' };

  constructor() {
    const query = inject(ActivatedRoute).snapshot.queryParamMap;
    const product = query.get('product');
    if (product) {
      this.openCreateModal();
      this.selectedProductId = product;
      this.stock = Number(query.get('quantity')) || 1;
    }
  }

  filteredOffers = computed(() => {
    const term = this.searchTerm().trim().toLowerCase();
    return this.farmerOffers().filter(({ product, offer }) =>
      product.name.toLowerCase().includes(term) &&
      (this.statusFilter() === 'Tous' || this.statusFilter() === offer.ms2Status));
  });

  openCreateModal() {
    this.modalMode.set('create');
    this.editingOfferId.set(null);
    this.selectedProductId = this.allProducts()[0]?.id ?? '';
    this.price = 5;
    this.stock = 1;
    this.date = new Date().toISOString().slice(0, 10);
    this.publish = true;
    this.showModal.set(true);
  }

  openEditModal({ product, offer }: { product: Product; offer: FarmerOffer }) {
    this.modalMode.set('edit');
    this.editingOfferId.set(offer.id);
    this.selectedProductId = product.id;
    this.price = offer.price;
    this.stock = offer.availableStock;
    this.date = offer.harvestDate;
    this.showModal.set(true);
  }

  saveOffer() {
    const farmer = this.productService.getActiveFarmerUuid();
    if (!farmer || !this.allProducts().some(p => p.id === this.selectedProductId) ||
        !(this.price >= 0.01) || !(this.stock >= 0.01) || !this.date)
      return this.showToast('Vérifiez le produit, le prix, le stock et la date.');
    const dto = { produitId: this.selectedProductId, agriculteurId: farmer,
      prix: this.price, quantite: this.stock, dateDisponibilite: this.date };
    const id = this.editingOfferId();
    this.run(id ? this.productService.updateOfferApi(id, dto) :
      this.productService.createOfferApi(dto, this.publish), 'Offre enregistrée.');
  }

  changeStatus(id: string, action: 'publish' | 'withdraw' | 'archive') {
    if (action === 'archive' && !confirm('Archiver cette offre ?')) return;
    const request = action === 'publish' ? this.productService.publishOfferApi(id)
      : action === 'withdraw' ? this.productService.withdrawOfferApi(id) : this.productService.archiveOfferApi(id);
    this.run(request, 'Statut de l’offre mis à jour.');
  }

  private run(request: Observable<unknown>, message: string) {
    if (this.busy()) return;
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => { this.showModal.set(false); this.showToast(message); },
      error: err => this.showToast(err.message),
    });
  }

  private showToast(msg: string) {
    this.toastMessage.set(msg);
    setTimeout(() => this.toastMessage.set(''), 4500);
  }
}
