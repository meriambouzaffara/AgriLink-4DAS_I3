package com.agrilink.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record OrderItemRequest(
        @Schema(description = "Identifiant du produit", example = "101", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Positive Long produitId,
        @Schema(description = "Quantité positive, au plus trois décimales", example = "10.000", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantite
) {
}
