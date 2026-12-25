export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'IN_PREPARATION' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED';

export interface OrderItemResponse {
  id: number;
  produitId: number;
  quantite: number;
  prixUnitaire: number;
  sousTotal: number;
}

export interface OrderResponse {
  id: number;
  clientId: number;
  dateCommande: string;
  montantTotal: number;
  statut: OrderStatus;
  lignes: OrderItemResponse[];
}

export interface OrderRequest {
  deliveryAddress: string;
  lignes: { produitId: number; quantite: number }[];
}

export interface CatalogReference {
  produitId: number;
  offerId: string;
  productId: string;
  farmerId: string;
  name: string;
  category: string;
  imageUrl: string | null;
  unitPrice: number;
  availableQuantity: number | null;
}
