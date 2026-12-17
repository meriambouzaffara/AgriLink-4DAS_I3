package com.agrilink.agriculturalmanagementservice.dto;

import java.util.UUID;

public record ReservationQuantiteResponse(
        boolean reservee,
        UUID recolteId,
        Double quantiteRestante,
        String message
) {
}
