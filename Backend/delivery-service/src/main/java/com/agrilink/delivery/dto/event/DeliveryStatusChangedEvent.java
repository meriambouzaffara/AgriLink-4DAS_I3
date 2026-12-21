package com.agrilink.delivery.dto.event;

import com.agrilink.delivery.enums.DeliveryStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement JSON sortant publié par MS4 vers MS3 lors de la création ou du changement de statut d'une livraison.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeliveryStatusChangedEvent {

    public static final String EVENT_TYPE = "DELIVERY_STATUS_CHANGED";

    private UUID eventId;
    private String eventType;
    private UUID deliveryId;
    private UUID orderId;
    private DeliveryStatus status;

    @JsonFormat(shape = JsonFormat.Shape.STRING, timezone = "UTC")
    private Instant occurredAt;
}
