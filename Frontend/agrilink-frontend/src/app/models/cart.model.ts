export interface CartOffer {
  offerId: string;
  productId: string;
  farmerId: string;
  name: string;
  category?: string;
  imageUrl?: string | null;
  unitPrice: number;
  availableQuantity: number;
}

export interface CartItem extends CartOffer {
  quantity: number;
  ms3ProduitId?: number;
}
