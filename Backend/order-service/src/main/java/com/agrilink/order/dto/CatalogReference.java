package com.agrilink.order.dto;

import com.agrilink.order.entity.Ms2OfferReference;
import java.math.BigDecimal;

public record CatalogReference(Long produitId, String offerId, String productId, String farmerId,
                               String name, String category, String imageUrl, BigDecimal unitPrice,
                               BigDecimal availableQuantity) {
    // Snapshots deliberately omit a live stock assertion.
    public static CatalogReference from(Ms2OfferReference ref, BigDecimal available) {
        return new CatalogReference(ref.getProduitId(), ref.getOfferUuid(), ref.getProductUuid(),
                ref.getFarmerUuid(), ref.getProductName(), ref.getCategory(), ref.getImageUrl(),
                ref.getLastUnitPrice(), available);
    }
}
