package com.agrilink.usermanagementservice.dto.event;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evenement publie par MS1 lorsqu'un compte AGRICULTEUR est active ou desactive.
 */
public record AgriculteurStatusEvent(
        String eventId,
        UUID agriculteurId,
        boolean active,
        LocalDateTime occurredAt
) {
}
