import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { of, switchMap } from 'rxjs';
import { ProductService } from '../../../services/product.service';
import { MS2_CATEGORIES, Ms2Categorie } from '../../../models/ms2.model';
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
  readonly categories = MS2_CATEGORIES;
  readonly toastMessage = signal('');
  readonly isSubmitting = signal(false);
  readonly attachOffer = signal(false);
  readonly attachHarvest = signal(false);
  name = '';
  description = '';
  category: Ms2Categorie = 'FRUIT';
  image: File | null = null;
  price = 5;
  stock = 50;
  quantity = 100;
  date = new Date().toISOString().slice(0, 10);
  notes = '';

  submitProduct() {
    if (this.isSubmitting()) return;
    const farmer = this.productService.getActiveFarmerUuid();
    if (!farmer) return this.toastMessage.set('Reconnectez-vous avec votre compte agriculteur.');
    const today = new Date().toISOString().slice(0, 10);
    const publish = this.attachOffer();
    const harvest = this.attachHarvest();
    const date = harvest ? this.date : today;
    const total = harvest ? this.quantity : this.stock;
    if (!this.name.trim() || !this.description.trim())
      return this.toastMessage.set('Indiquez un nom et une description.');
    if (harvest && (!date || date > today || !(total >= 0.01)))
      return this.toastMessage.set('Vérifiez la date et la quantité récoltée.');
    if (publish && (!(this.price >= 0.01) || !(this.stock >= 0.01) || this.stock > total))
      return this.toastMessage.set('Vérifiez le prix et la quantité proposée par rapport à votre récolte.');
    this.isSubmitting.set(true);
    let created = false;
    this.productService.createProductApi({
      designation: this.name.trim(), description: this.description.trim(),
      categorie: this.category, creeParAgriculteurId: farmer,
    }, this.image).pipe(
      switchMap(product => {
        created = true;
        const ids = { produitId: product.id, agriculteurId: farmer };
        const declaration = harvest || publish
          ? this.productService.declareHarvestApi({ ...ids, quantiteTotale: total, dateRecolte: date,
              dateDisponibilite: date, description: this.notes })
          : of(null);
        return declaration.pipe(switchMap(() => publish
          ? this.productService.createOfferApi({ ...ids, prix: this.price, quantite: this.stock, dateDisponibilite: today }, true)
          : of(null)));
      }),
    ).subscribe({
      next: () => void this.router.navigateByUrl('/espace-agriculteur' + (publish ? '/offres' : harvest ? '/recoltes' : '')),
      error: err => {
        this.isSubmitting.set(created);
        this.toastMessage.set((created ? 'Produit créé. Complétez les étapes restantes depuis le tableau de bord. ' : '') + err.message);
      },
    });
  }
}
