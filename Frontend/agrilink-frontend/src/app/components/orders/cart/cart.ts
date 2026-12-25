import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { catchError, finalize, forkJoin, map, of, switchMap } from 'rxjs';
import { CartItem } from '../../../models/cart.model';
import { CartService } from '../../../services/cart.service';
import {
  addressError,
  formatMillis,
  subtotalMillis,
  toMillis,
  toOrderRequest,
  totalMillis,
} from '../../../services/cart-state';
import { CustomerContextService } from '../../../services/customer-context.service';
import { OrderApiService } from '../../../services/order-api.service';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-cart',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './cart.html',
  styleUrl: './cart.css',
})
export class Cart {
  readonly cart = inject(CartService);
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly api = inject(OrderApiService);
  private readonly customer = inject(CustomerContextService);
  readonly submitting = signal(false);
  readonly actionError = signal('');
  readonly deliveryAddress = signal('');
  readonly addressMessage = signal('');
  private addressEdited = false;

  constructor() {
    if (this.auth.session()?.primaryRole === 'CLIENT') {
      this.customer.getCustomer().subscribe({
        next: (user) => {
          if (!this.addressEdited) this.deliveryAddress.set(user.address?.trim() ?? '');
        },
        error: () => this.actionError.set('Impossible de vérifier votre profil client. Reconnectez-vous.'),
      });
    }
  }

  editAddress(value: string): void {
    this.addressEdited = true;
    this.deliveryAddress.set(value);
    this.addressMessage.set(addressError(value));
  }

  money(value: number): string {
    return formatMillis(toMillis(value));
  }
  lineTotal(item: CartItem): string {
    return formatMillis(subtotalMillis(item));
  }
  total(): string {
    return formatMillis(this.cart.estimatedTotalMillis());
  }

  setQuantity(item: CartItem, value: number, input?: HTMLInputElement): void {
    this.actionError.set('');
    try {
      this.cart.setQuantity(item.offerId, value);
    } catch (error) {
      this.actionError.set((error as Error).message);
      if (input) input.value = String(item.quantity);
    }
  }

  adjust(item: CartItem, step: number): void {
    const next = (toMillis(item.quantity) + step * 1000) / 1000;
    this.setQuantity(item, Math.min(item.availableQuantity, next));
  }

  private resolve(item: CartItem) {
    return this.api.resolveOffer(item.offerId).pipe(
      map((ref) => {
        if (
          ref.offerId !== item.offerId ||
          ref.productId !== item.productId ||
          ref.farmerId !== item.farmerId ||
          ref.availableQuantity == null
        )
          throw new Error();
        const line: CartItem = {
          ...item,
          ms3ProduitId: ref.produitId,
          name: ref.name,
          category: ref.category,
          unitPrice: ref.unitPrice,
          availableQuantity: ref.availableQuantity,
          imageUrl: ref.imageUrl,
        };
        const error =
          line.quantity > line.availableQuantity
            ? `${line.name} : stock insuffisant, ${line.availableQuantity} kg disponibles.`
            : '';
        return { line, error };
      }),
      catchError((err: HttpErrorResponse) =>
        of(
          err.status === 404
            ? {
                line: { ...item, availableQuantity: 0 },
                error: `${item.name} : offre indisponible ou retirée.`,
              }
            : { line: item, error: `Impossible de vérifier l’offre de ${item.name}. Réessayez.` },
        ),
      ),
    );
  }

  submit(): void {
    if (this.submitting() || !this.cart.lineCount()) return;
    const session = this.auth.session();
    if (!session) {
      void this.router.navigate(['/login'], { queryParams: { redirect: '/panier' } });
      return;
    }
    const address = this.deliveryAddress();
    this.addressMessage.set(addressError(address));
    if (this.addressMessage()) return;
    const original = this.cart.items();
    let resolved: CartItem[] = [];
    this.actionError.set('');
    this.submitting.set(true);
    this.customer
      .getCustomerId()
      .pipe(
        switchMap(() => forkJoin(original.map((item) => this.resolve(item)))),
        switchMap((results) => {
          if (this.cart.items() !== original || session.keycloakId !== this.auth.session()?.keycloakId)
            throw new Error('Votre panier a changé. Vérifiez-le avant de continuer.');
          resolved = results.map((r) => r.line);
          totalMillis(resolved);
          this.cart.replace(resolved);
          const errors = results.map((r) => r.error).filter(Boolean);
          if (errors.length) throw new Error(errors.join(' '));
          return this.api.createOrder(toOrderRequest(resolved, address));
        }),
        finalize(() => this.submitting.set(false)),
      )
      .subscribe({
        next: (order) => {
          if (this.cart.items() === resolved) this.cart.clear();
          void this.router.navigate(['/commandes', order.id]);
        },
        error: (error) =>
          this.actionError.set(
            error instanceof HttpErrorResponse
              ? 'Vérification du profil client impossible. Veuillez vous reconnecter.'
              : error.message,
          ),
      });
  }
}
