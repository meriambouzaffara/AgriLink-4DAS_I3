package com.agrilink.agriculturalmanagementservice.dto.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evenement recu depuis MS1 lors de l'activation ou la desactivation d'un agriculteur.
 */
public record AgriculteurStatusEvent(
        String eventId,
        UUID agriculteurId,
        boolean active,
        LocalDateTime occurredAt
) {
}
