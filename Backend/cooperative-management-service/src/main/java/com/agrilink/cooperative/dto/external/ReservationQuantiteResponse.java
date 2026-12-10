package com.agrilink.cooperative.dto.external;

import java.util.UUID;

public record ReservationQuantiteResponse(
        boolean reservee,
        UUID recolteId,
        Double quantiteRestante,
        String message
) {
}
