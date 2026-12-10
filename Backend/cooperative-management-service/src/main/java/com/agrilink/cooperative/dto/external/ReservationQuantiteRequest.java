package com.agrilink.cooperative.dto.external;

import java.math.BigDecimal;

public record ReservationQuantiteRequest(
        BigDecimal quantite,
        Long propositionId,
        Long annonceId
) {
}
