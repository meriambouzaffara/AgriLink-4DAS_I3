package com.agrilink.delivery.event;

import com.agrilink.delivery.enums.DeliveryStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement interne Spring déclenché dans la transaction métier de MS4 et traité après commit (AFTER_COMMIT).
 */
public record DeliveryStatusChangedDomainEvent(
        UUID deliveryId,
        UUID orderId,
        DeliveryStatus status,
        Instant occurredAt
) {
}
