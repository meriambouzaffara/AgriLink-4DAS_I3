import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { Product } from '../../../models/product.model';
import { MS2_CATEGORIES, Ms2Categorie } from '../../../models/ms2.model';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { ProductService } from '../../../services/product.service';
import { FarmerHeader } from '../farmer-header/farmer-header';

@Component({
  selector: 'app-farmer-overview',
  standalone: true,
  imports: [FormsModule, CommonModule, RouterModule, FarmerHeader],
  templateUrl: './farmer-overview.html',
  styleUrl: './farmer-overview.css'
})
export class FarmerOverview {
  private productService = inject(ProductService);

  farmer = computed(() => this.productService.getCurrentFarmer());
  farmerOffers = computed(() => this.productService.getOffersByFarmer(this.farmer().id).filter(i => i.offer.ms2Status === "PUBLIEE"));
  farmerHarvests = computed(() => this.productService.getHarvestsByFarmer(this.farmer().id));

  totalStockKg = computed(() => {
    return this.farmerOffers().reduce((acc, curr) => acc + (curr.offer.availableStock || 0), 0);
  });

  totalHarvestedQty = computed(() => {
    return this.farmerHarvests()
      .filter(h => h.status === 'Récoltée' || h.status === 'Commercialisée')
      .reduce((acc, curr) => acc + (curr.quantity || 0), 0);
  });

  readonly products = computed(() => this.productService.getFarmerProducts().filter(p => p.ownerId === this.farmer().id));
  readonly categories = MS2_CATEGORIES;
  readonly busy = signal(false);
  readonly message = signal('');
  readonly editing = signal<string | null>(null);
  name = '';
  description = '';
  category: Ms2Categorie = 'FRUIT';

  edit(product: Product) {
    this.message.set('');
    this.editing.set(product.id);
    this.name = product.name;
    this.description = product.fullDescription;
    this.category = product.ms2Category;
  }

  save(product: Product) {
    if (!this.name.trim() || !this.description.trim()) return this.message.set('Nom et description obligatoires.');
    this.busy.set(true);
    this.productService.updateProductApi(product.id, {
      designation: this.name.trim(), description: this.description.trim(),
      categorie: this.category, creeParAgriculteurId: product.ownerId,
    }).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => { this.editing.set(null); this.message.set('Produit modifié.'); },
      error: err => this.message.set(err.message),
    });
  }

  remove(product: Product) {
    if (!confirm(`Supprimer « ${product.name} » ?`)) return;
    this.busy.set(true);
    this.productService.deleteProductApi(product.id).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => this.message.set('Produit supprimé.'),
      error: err => this.message.set(err.message),
    });
  }
}
