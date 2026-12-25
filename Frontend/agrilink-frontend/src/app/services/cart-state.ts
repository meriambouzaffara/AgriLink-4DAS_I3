import type { CartItem, CartOffer } from '../models/cart.model';
import type { OrderRequest } from '../models/order.model';
const LIMIT = 99_999_999_999;
export function toMillis(value: number): number {
  if (!Number.isFinite(value) || value < 0) throw new Error('Nombre invalide.');
  const raw = value.toString();
  if (!/^\d+(?:\.\d{1,3})?$/.test(raw)) throw new Error('Trois décimales maximum.');
  const [whole, fraction = ''] = raw.split('.');
  const n = Number(whole) * 1000 + Number(fraction.padEnd(3, '0'));
  if (!Number.isSafeInteger(n) || n > LIMIT) throw new Error('Valeur trop élevée.');
  return n;
}
export function formatMillis(value: number): string {
  return (value / 1000).toFixed(3);
}
export function subtotalMillis(item: CartItem): number {
  const n = toMillis(item.unitPrice) * toMillis(item.quantity);
  if (!Number.isSafeInteger(n)) throw new Error('Montant trop élevé.');
  return Math.floor((n + 500) / 1000); // HALF_UP
}
export function totalMillis(items: CartItem[]): number {
  return items.reduce((sum, item) => {
    const n = sum + subtotalMillis(item);
    if (!Number.isSafeInteger(n)) throw new Error('Montant trop élevé.');
    return n;
  }, 0);
}
function validOffer(item: CartOffer): boolean {
  return (
    [item.offerId, item.productId, item.farmerId, item.name].every(
      (v) => typeof v === 'string' && v.trim(),
    ) &&
    toMillis(item.unitPrice) > 0 &&
    toMillis(item.availableQuantity) >= 0
  );
}

export function readCart(raw: string | null): CartItem[] {
  if (!raw) return [];
  try {
    const items: CartItem[] = JSON.parse(raw);
    if (!Array.isArray(items) || items.some((i) => !validOffer(i) || !toMillis(i.quantity))) return [];
    if (new Set(items.map((i) => i.offerId)).size !== items.length) return [];
    totalMillis(items);
    return items;
  } catch {
    return [];
  }
}

function checked(items: CartItem[]): CartItem[] {
  totalMillis(items);
  return items;
}

export function setCartQuantity(items: CartItem[], id: string, quantity: number): CartItem[] {
  const item = items.find((i) => i.offerId === id);
  if (!item) throw new Error('Offre absente du panier.');
  if (!toMillis(quantity)) throw new Error('La quantité doit être positive.');
  if (quantity > item.availableQuantity) throw new Error('Stock disponible insuffisant.');
  return checked(items.map((i) => (i === item ? { ...i, quantity } : i)));
}

export function addCartProduct(items: CartItem[], offer: CartOffer, quantity: number): CartItem[] {
  if (!validOffer(offer)) throw new Error('Offre indisponible.');
  if (!toMillis(quantity)) throw new Error('La quantité doit être positive.');
  const existing = items.find((i) => i.offerId === offer.offerId);
  const sum = toMillis(existing?.quantity ?? 0) + toMillis(quantity);
  if (sum > toMillis(offer.availableQuantity)) throw new Error('Stock disponible insuffisant.');
  const line = { ...offer, quantity: sum / 1000 };
  return checked(existing ? items.map((i) => (i === existing ? line : i)) : [...items, line]);
}

export function removeOffer(items: CartItem[], id: string): CartItem[] {
  return items.filter((item) => item.offerId !== id);
}

export function mergeCarts(client: CartItem[], guest: CartItem[]): CartItem[] {
  const lines = new Map(client.map((item) => [item.offerId, item]));
  for (const item of guest) {
    const old = lines.get(item.offerId);
    if (!old) lines.set(item.offerId, item);
    else {
      const sum = toMillis(old.quantity) + toMillis(item.quantity);
      // Keep an unavailable line visible for removal, never persist a zero quantity.
      lines.set(item.offerId, {
        ...item,
        quantity: item.availableQuantity ? Math.min(item.availableQuantity, sum / 1000) : old.quantity,
      });
    }
  }
  return checked([...lines.values()]);
}

export function addressError(address: string): string {
  if (!address.trim()) return 'Saisissez une adresse de livraison.';
  if (/\p{Cc}/u.test(address)) return 'Utilisez uniquement des caractères imprimables.';
  return address.trim().length > 255 ? 'L’adresse de livraison ne doit pas dépasser 255 caractères.' : '';
}

export function toOrderRequest(items: CartItem[], address: string): OrderRequest {
  if (!items.length) throw new Error('Le panier est vide.');
  const error = addressError(address);
  if (error) throw new Error(error);
  return {
    deliveryAddress: address.trim(),
    lignes: items.map((item) => {
      if (!validOffer(item) || !toMillis(item.quantity) || item.quantity > item.availableQuantity)
        throw new Error(`${item.name} : stock insuffisant (${item.availableQuantity} kg disponibles).`);
      const produitId = item.ms3ProduitId;
      if (!produitId || !Number.isSafeInteger(produitId) || produitId < 1000)
        throw new Error(`Offre non vérifiée pour ${item.name}.`);
      return { produitId, quantite: item.quantity };
    }),
  };
}
