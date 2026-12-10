package com.agrilink.agriculturalmanagementservice.dto.event;

import java.math.BigDecimal;
import java.util.UUID;

public record QuantiteRecolteRecueEvent(
        UUID evenementId,
        UUID recolteId,
        BigDecimal quantiteRecue
) {
}
