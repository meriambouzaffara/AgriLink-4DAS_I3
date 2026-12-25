import { computed, effect, inject, Injectable, signal } from '@angular/core';
import { CartItem, CartOffer } from '../models/cart.model';
import { AuthService } from './auth.service';
import {
  addCartProduct,
  mergeCarts,
  readCart,
  removeOffer,
  setCartQuantity,
  totalMillis,
} from './cart-state';

const guestKey = 'agrilink.ms3.cart.v3.guest';

@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly auth = inject(AuthService);
  private readonly state = signal<CartItem[]>([]);
  private activeKey = '';
  private readonly memory = new Map<string, CartItem[]>();
  readonly items = this.state.asReadonly();
  readonly lineCount = computed(() => this.items().length);
  readonly estimatedTotalMillis = computed(() => totalMillis(this.items()));

  constructor() {
    this.syncScope();
    effect(() => this.syncScope());
  }

  private syncScope(): void {
    const session = this.auth.session();
    const client = session?.primaryRole === 'CLIENT' && session.keycloakId;
    const key = client ? `agrilink.ms3.cart.v3.${client}` : guestKey;
    if (key === this.activeKey) return;
    this.activeKey = key;
    const items = this.restore(key);
    const guest = client ? this.restore(guestKey) : [];
    if (guest.length) {
      this.replace(mergeCarts(items, guest));
      this.store(guestKey, []);
    } else this.state.set(items);
  }

  private restore(key: string): CartItem[] {
    try {
      return this.memory.get(key) ?? readCart(localStorage.getItem(key));
    } catch {
      return [];
    }
  }

  private store(key: string, items: CartItem[]): void {
    this.memory.set(key, items);
    try {
      if (items.length) localStorage.setItem(key, JSON.stringify(items));
      else localStorage.removeItem(key);
    } catch {
      /* Private browsing can disable storage. */
    }
  }

  replace(items: CartItem[]): void {
    this.state.set(items);
    this.store(this.activeKey, items);
  }

  add(offer: CartOffer, quantity: number): void {
    this.syncScope();
    this.replace(addCartProduct(this.items(), offer, quantity));
  }

  remove(id: string): void {
    this.replace(removeOffer(this.items(), id));
  }
  setQuantity(id: string, quantity: number): void {
    this.replace(setCartQuantity(this.items(), id, quantity));
  }
  clear(): void {
    this.replace([]);
  }
}
