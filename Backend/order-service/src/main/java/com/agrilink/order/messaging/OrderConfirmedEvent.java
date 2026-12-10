package com.agrilink.order.messaging;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Immutable snapshot for the MS3-owned order confirmation queue. */
public record OrderConfirmedEvent(
        UUID eventId,
        String eventType,
        UUID orderId,
        UUID customerId,
        String deliveryAddress,
        BigDecimal totalAmount,
        OffsetDateTime confirmedAt,
        List<OrderLine> lines,
        boolean syntheticDemo
) {
    public static final String TYPE = "ORDER_CONFIRMED";

    public record OrderLine(Long productId, BigDecimal quantity, BigDecimal unitPrice) {
    }

    public static OrderConfirmedEvent from(Order order) {
        if (order.getStatut() != OrderStatus.CONFIRMED || order.getId() == null
                || order.getExternalOrderId() == null || order.getExternalCustomerId() == null
                || order.getDeliveryAddress() == null || order.getDeliveryAddress().isBlank()
                || order.getDeliveryAddress().length() > 255
                || order.getDeliveryAddress().chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Only a persisted confirmed order can produce an event");
        }
        List<OrderLine> lines = order.getLignes().stream()
                .map(item -> new OrderLine(item.getProduitId(), item.getQuantite(), item.getPrixUnitaire()))
                .toList();
        return new OrderConfirmedEvent(UUID.randomUUID(), TYPE, order.getExternalOrderId(), order.getExternalCustomerId(),
                order.getDeliveryAddress(),
                order.getMontantTotal(), OffsetDateTime.now(ZoneOffset.UTC), lines, false);
    }

    public static OrderConfirmedEvent demoSample() {
        return new OrderConfirmedEvent(UUID.randomUUID(), TYPE, UUID.randomUUID(), UUID.randomUUID(),
                "Fictional demo address, Tunis",
                new BigDecimal("5.000"), OffsetDateTime.now(ZoneOffset.UTC),
                List.of(new OrderLine(101L, BigDecimal.ONE, new BigDecimal("5.000"))), true);
    }
}
