import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { finalize, Observable } from 'rxjs';
import { ProductService } from '../../../services/product.service';
import { Harvest } from '../../../models/product.model';
import { FarmerHeader } from '../farmer-header/farmer-header';

@Component({
  selector: 'app-farmer-harvests',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, FarmerHeader],
  templateUrl: './farmer-harvests.html',
  styleUrl: './farmer-harvests.css'
})
export class FarmerHarvests {
  private productService = inject(ProductService);
  private router = inject(Router);

  farmer = computed(() => this.productService.getCurrentFarmer());
  allProducts = computed(() => this.productService.getFarmerProducts());
  farmerHarvests = computed(() => this.productService.getHarvestsByFarmer(this.farmer().id));

  readonly toastMessage = signal('');
  readonly showModal = signal(false);
  readonly busy = signal(false);
  readonly statusFilter = signal('Tous');
  readonly statuses = { DISPONIBLE: 'Disponible', PARTIELLEMENT_DISPONIBLE: 'Partiellement disponible',
    ENDOMMAGEE: 'Endommagée', INDISPONIBLE: 'Indisponible' };
  readonly filteredHarvests = computed(() => this.farmerHarvests()
    .filter(h => this.statusFilter() === 'Tous' || h.ms2Status === this.statusFilter()));
  editingId: string | null = null;
  productId = '';
  date = '';
  availableDate = '';
  quantity = 1;
  notes = '';

  openCreateModal() {
    this.editingId = null;
    this.productId = this.allProducts()[0]?.id ?? '';
    this.date = this.availableDate = new Date().toISOString().slice(0, 10);
    this.quantity = 1;
    this.notes = '';
    this.showModal.set(true);
  }

  openEditModal(h: Harvest) {
    this.editingId = h.id;
    this.productId = h.productId;
    this.date = h.harvestDate;
    this.availableDate = h.availableDate;
    this.quantity = h.quantity;
    this.notes = h.notes ?? '';
    this.showModal.set(true);
  }

  saveHarvest() {
    const farmer = this.productService.getActiveFarmerUuid();
    if (!farmer || !this.productId || !(this.quantity >= 0.01) || !this.date || this.availableDate < this.date)
      return this.showToast('Vérifiez le produit, la quantité et les dates.');
    const dto = { produitId: this.productId, agriculteurId: farmer, quantiteTotale: this.quantity,
      dateRecolte: this.date, dateDisponibilite: this.availableDate, description: this.notes };
    this.run(this.editingId ? this.productService.updateHarvestApi(this.editingId, dto)
      : this.productService.declareHarvestApi(dto));
  }

  toggleAvailability(h: Harvest) {
    if (h.syncedWithStock && !confirm('Rendre cette récolte indisponible ? Le stock disponible sera remis à zéro. Réactiver le statut ne rétablit pas la quantité.')) return;
    this.run(this.productService.updateHarvestStatusApi(h.id, h.syncedWithStock ? 'INDISPONIBLE' : 'DISPONIBLE'));
  }

  private run(request: Observable<unknown>) {
    if (this.busy()) return;
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => { this.showModal.set(false); this.showToast('Récolte enregistrée.'); },
      error: err => this.showToast(err.message),
    });
  }

  convertHarvestToOffer(h: Harvest) {
    void this.router.navigate(['/espace-agriculteur/offres'], {
      queryParams: { product: h.productId, quantity: h.availableQuantity },
    });
  }

  private showToast(msg: string) {
    this.toastMessage.set(msg);
    setTimeout(() => this.toastMessage.set(''), 4500);
  }
}
