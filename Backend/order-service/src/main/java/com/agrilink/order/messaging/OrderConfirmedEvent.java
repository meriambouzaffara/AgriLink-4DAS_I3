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
        Long orderId,
        Long customerId,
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
        if (order.getStatut() != OrderStatus.CONFIRMED || order.getId() == null) {
            throw new IllegalArgumentException("Only a persisted confirmed order can produce an event");
        }
        List<OrderLine> lines = order.getLignes().stream()
                .map(item -> new OrderLine(item.getProduitId(), item.getQuantite(), item.getPrixUnitaire()))
                .toList();
        return new OrderConfirmedEvent(UUID.randomUUID(), TYPE, order.getId(), order.getClientId(),
                order.getDeliveryAddress(),
                order.getMontantTotal(), OffsetDateTime.now(ZoneOffset.UTC), lines, false);
    }

    public static OrderConfirmedEvent demoSample() {
        return new OrderConfirmedEvent(UUID.randomUUID(), TYPE, 9_000_000_001L, 9_000_000_002L,
                "Fictional demo address, Tunis",
                new BigDecimal("5.000"), OffsetDateTime.now(ZoneOffset.UTC),
                List.of(new OrderLine(101L, BigDecimal.ONE, new BigDecimal("5.000"))), true);
    }
}
