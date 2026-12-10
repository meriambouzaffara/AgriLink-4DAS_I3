package com.agrilink.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record OrderItemResponse(
        @Schema(example = "1")
        Long id,
        @Schema(example = "101")
        Long produitId,
        @Schema(example = "10.000")
        BigDecimal quantite,
        @Schema(description = "Prix unitaire figé en TND", example = "5.000")
        BigDecimal prixUnitaire,
        @Schema(description = "Sous-total en TND", example = "50.000")
        BigDecimal sousTotal
) {
}
