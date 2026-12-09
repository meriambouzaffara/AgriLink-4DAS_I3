package com.agrilink.order.messaging;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderStatus;
import com.agrilink.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;

/** Applies delivery updates under the same row lock used by confirmation and cancellation. */
@Service
public class DeliveryStatusHandler {
    private static final Logger log = LoggerFactory.getLogger(DeliveryStatusHandler.class);
    private final OrderRepository orders;

    public DeliveryStatusHandler(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    public void apply(DeliveryStatusChangedEvent event) {
        if (!valid(event)) {
            log.warn("Discarding invalid MS4 delivery status event");
            return;
        }
        Order order = orders.findByIdForUpdate(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Ignoring MS4 delivery event {} for unknown order {}", event.eventId(), event.orderId());
            return;
        }
        OrderStatus current = order.getStatut();
        if (current == OrderStatus.PENDING || current == OrderStatus.CANCELLED || current == OrderStatus.DELIVERED) {
            log.info("Ignoring MS4 event {} for order {} in state {}", event.eventId(), order.getId(), current);
            return;
        }
        if (order.getDeliveryId() != null && !order.getDeliveryId().equals(event.deliveryId())) {
            log.warn("Ignoring MS4 event {} with mismatched delivery ID for order {}", event.eventId(), order.getId());
            return;
        }
        OrderStatus target = targetStatus(event.status());
        if (target == null) return; // FAILED and CANCELLED never change order or stock.
        if (rank(target) < rank(current)) return; // Late events cannot move an order backwards.
        boolean changed = false;
        if (order.getDeliveryId() == null) {
            order.setDeliveryId(event.deliveryId());
            changed = true;
        }
        if (target != current) {
            order.setStatut(target);
            changed = true;
        }
        if (changed) orders.saveAndFlush(order);
    }

    private boolean valid(DeliveryStatusChangedEvent event) {
        return event != null && event.eventId() != null
                && DeliveryStatusChangedEvent.TYPE.equals(event.eventType())
                && event.deliveryId() != null && event.orderId() != null && event.orderId() > 0
                && event.occurredAt() != null && ZoneOffset.UTC.equals(event.occurredAt().getOffset())
                && targetStatusKnown(event.status());
    }

    private boolean targetStatusKnown(String status) {
        return status != null && switch (status) {
            case "PENDING", "ASSIGNED", "PICKED_UP", "IN_TRANSIT", "DELIVERED", "FAILED", "CANCELLED" -> true;
            default -> false;
        };
    }

    private OrderStatus targetStatus(String status) {
        return switch (status) {
            case "PENDING" -> OrderStatus.CONFIRMED;
            case "ASSIGNED" -> OrderStatus.IN_PREPARATION;
            case "PICKED_UP", "IN_TRANSIT" -> OrderStatus.SHIPPED;
            case "DELIVERED" -> OrderStatus.DELIVERED;
            case "FAILED", "CANCELLED" -> null;
            default -> throw new IllegalArgumentException("Unvalidated delivery status");
        };
    }

    private int rank(OrderStatus status) {
        return switch (status) {
            case PENDING -> 0;
            case CONFIRMED -> 1;
            case IN_PREPARATION -> 2;
            case SHIPPED -> 3;
            case DELIVERED -> 4;
            case CANCELLED -> 5;
        };
    }
}
