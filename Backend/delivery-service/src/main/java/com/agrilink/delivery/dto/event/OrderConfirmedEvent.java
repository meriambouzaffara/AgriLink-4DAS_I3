package com.agrilink.delivery.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Événement JSON entrant émis par MS3 (order-service) lors de la confirmation d'une commande.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class OrderConfirmedEvent {

    private String eventId;
    private String eventType;
    private String orderId;
    private String customerId;
    private BigDecimal totalAmount;
    private String deliveryAddress;
    private Instant confirmedAt;
    private List<OrderLinePayload> lines;
    private Boolean syntheticDemo;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OrderLinePayload {
        private Long productId;
        private Integer quantity;
        private BigDecimal unitPrice;
    }
}
