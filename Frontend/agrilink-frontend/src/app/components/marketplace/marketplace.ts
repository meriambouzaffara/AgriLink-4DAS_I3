import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { ProductService } from '../../services/product.service';
import { CartService } from '../../services/cart.service';
import { AuthService } from '../../services/auth.service';
import { SuiviRecolteService } from '../../services/suivi-recolte.service';
import { formatMillis } from '../../services/cart-state';
import { Product } from '../../models/product.model';

@Component({
  selector: 'app-marketplace',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  templateUrl: './marketplace.html',
  styleUrl: './marketplace.css'
})
export class Marketplace implements OnInit {
  private productService = inject(ProductService);
  private suiviService = inject(SuiviRecolteService);
  readonly cart = inject(CartService);
  readonly auth = inject(AuthService);
  readonly formatMillis = formatMillis;

  readonly isLoading = this.productService.isLoading;
  readonly lastError = this.productService.lastError;
  readonly controlledProductIds = signal<Set<string>>(new Set());

  // Filters & State
  selectedCategory = signal<string>('Tous les produits');
  searchQuery = signal<string>('');
  onlyBio = signal<boolean>(false);
  onlyNonTraite = signal<boolean>(false);
  sortBy = signal<string>('popular');

  allProducts = computed(() => this.productService.getProducts());

  categories = computed(() => {
    const prods = this.allProducts();
    return [
      { id: 'Tous les produits', label: 'Tous les produits', icon: '✨', count: prods.length },
      { id: 'Bio / Non Traité', label: 'Bio / Non Traité', icon: '🌱', count: prods.filter(p => p.isBio || p.isNonTraite).length },
      { id: 'Fruits', label: 'Fruits', icon: '🍎', count: prods.filter(p => p.category === 'Fruits').length },
      { id: 'Legumes', label: 'Légumes', icon: '🥬', count: prods.filter(p => p.category === 'Legumes').length },
      { id: 'Herbes', label: 'Herbes Aromatiques', icon: '🌿', count: prods.filter(p => p.category === 'Herbes').length },
      { id: 'Epicerie', label: 'Épicerie Fermière', icon: '🍯', count: prods.filter(p => p.category === 'Epicerie').length }
    ];
  });

  ngOnInit(): void {
    this.productService.loadCatalogFromBackend();
    this.loadControlledProducts();
  }

  refreshCatalog(): void {
    this.productService.loadCatalogFromBackend();
    this.loadControlledProducts();
  }

  private loadControlledProducts(): void {
    this.suiviService
      .getControlledProductIds()
      .pipe(catchError(() => of([] as string[])))
      .subscribe(ids => {
        this.controlledProductIds.set(new Set(ids ?? []));
      });
  }

  isProductControlled(productId: string): boolean {
    return this.controlledProductIds().has(productId);
  }

  filteredProducts = computed(() => {
    let list = this.allProducts();
    const cat = this.selectedCategory();
    const query = this.searchQuery().trim().toLowerCase();
    const bio = this.onlyBio();
    const nonTraite = this.onlyNonTraite();

    if (cat === 'Fruits') {
      list = list.filter(p => p.category === 'Fruits');
    } else if (cat === 'Legumes') {
      list = list.filter(p => p.category === 'Legumes');
    } else if (cat === 'Epicerie') {
      list = list.filter(p => p.category === 'Epicerie');
    } else if (cat === 'Herbes') {
      list = list.filter(p => p.category === 'Herbes');
    } else if (cat === 'Bio / Non Traité') {
      list = list.filter(p => p.isBio || p.isNonTraite);
    }

    if (query) {
      list = list.filter(p =>
        p.name.toLowerCase().includes(query) ||
        p.tags.some(t => t.toLowerCase().includes(query)) ||
        p.offers.some(o => o.farmerName.toLowerCase().includes(query) || o.location.toLowerCase().includes(query))
      );
    }

    if (bio) {
      list = list.filter(p => p.isBio);
    }

    if (nonTraite) {
      list = list.filter(p => p.isNonTraite);
    }

    // Sort
    if (this.sortBy() === 'offers') {
      list = [...list].sort((a, b) => b.offers.length - a.offers.length);
    } else if (this.sortBy() === 'rating') {
      list = [...list].sort((a, b) => b.rating - a.rating);
    }

    return list;
  });

  selectCategory(catId: string) {
    this.selectedCategory.set(catId);
  }

  clearFilters() {
    this.selectedCategory.set('Tous les produits');
    this.searchQuery.set('');
    this.onlyBio.set(false);
    this.onlyNonTraite.set(false);
  }

  removeCategoryFilter() {
    this.selectedCategory.set('Tous les produits');
  }

  getFarmersCount(product: Product): number {
    return product.offers.length;
  }
}
