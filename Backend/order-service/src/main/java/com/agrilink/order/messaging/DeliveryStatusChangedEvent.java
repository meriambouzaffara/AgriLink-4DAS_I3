package com.agrilink.order.messaging;

import java.time.OffsetDateTime;
import java.util.UUID;

/** JSON contract shared with MS4; no MS4 Java class is required. */
public record DeliveryStatusChangedEvent(
        UUID eventId,
        String eventType,
        UUID deliveryId,
        UUID orderId,
        String status,
        OffsetDateTime occurredAt
) {
    public static final String TYPE = "DELIVERY_STATUS_CHANGED";
}
