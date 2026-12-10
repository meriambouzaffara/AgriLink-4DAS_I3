package com.agrilink.agriculturalmanagementservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ReservationQuantiteRequest(
        @NotNull @DecimalMin("0.01") BigDecimal quantite,
        @NotNull Long propositionId,
        @NotNull Long annonceId
) {
}
