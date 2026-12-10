package com.agrilink.order.messaging;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderStatus;
import com.agrilink.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeliveryStatusHandlerTests {
    private static final UUID DELIVERY_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private final OrderRepository orders = mock(OrderRepository.class);
    private final DeliveryStatusHandler handler = new DeliveryStatusHandler(orders);
    private Order order;

    @BeforeEach
    void setUp() {
        order = new Order();
        order.setId(125L);
        order.initializeExternalOrderId();
        order.setStatut(OrderStatus.CONFIRMED);
        when(orders.findByExternalOrderIdForUpdate(order.getExternalOrderId())).thenReturn(Optional.of(order));
    }

    @Test
    void allSevenAgreedStatusesMapWithoutStockCalls() {
        handler.apply(event("PENDING"));
        assertEquals(OrderStatus.CONFIRMED, order.getStatut());
        assertEquals(DELIVERY_ID, order.getDeliveryId());
        handler.apply(event("ASSIGNED"));
        assertEquals(OrderStatus.IN_PREPARATION, order.getStatut());
        handler.apply(event("PICKED_UP"));
        assertEquals(OrderStatus.SHIPPED, order.getStatut());
        handler.apply(event("IN_TRANSIT"));
        assertEquals(OrderStatus.SHIPPED, order.getStatut());
        handler.apply(event("FAILED"));
        assertEquals(OrderStatus.SHIPPED, order.getStatut());
        handler.apply(event("CANCELLED"));
        assertEquals(OrderStatus.SHIPPED, order.getStatut());
        handler.apply(event("DELIVERED"));
        assertEquals(OrderStatus.DELIVERED, order.getStatut());
        verify(orders, times(4)).saveAndFlush(order);
    }

    @Test
    void duplicatesAndOutOfOrderEventsNeverReopenOrder() {
        handler.apply(event("IN_TRANSIT")); // Valid later update before ASSIGNED.
        assertEquals(OrderStatus.SHIPPED, order.getStatut());
        handler.apply(event("ASSIGNED"));
        handler.apply(event("IN_TRANSIT"));
        verify(orders, times(1)).saveAndFlush(order);
        handler.apply(event("DELIVERED"));
        handler.apply(event("PICKED_UP"));
        assertEquals(OrderStatus.DELIVERED, order.getStatut());
        verify(orders, times(2)).saveAndFlush(order);
    }

    @Test
    void initialFailedEventBindsDeliveryWithoutChangingStatus() {
        handler.apply(event("FAILED"));
        assertEquals(DELIVERY_ID, order.getDeliveryId());
        assertEquals(OrderStatus.CONFIRMED, order.getStatut());
        verify(orders, times(1)).saveAndFlush(order);
    }

    @Test
    void pendingCancelledAndDeliveredOrdersAreTerminalForDeliveryUpdates() {
        for (OrderStatus state : new OrderStatus[]{OrderStatus.PENDING, OrderStatus.CANCELLED, OrderStatus.DELIVERED}) {
            order.setStatut(state);
            handler.apply(event("DELIVERED"));
            assertEquals(state, order.getStatut());
        }
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void mismatchedDeliveryAndUnknownOrdersAreIgnored() {
        order.setDeliveryId(UUID.randomUUID());
        handler.apply(event("DELIVERED"));
        assertEquals(OrderStatus.CONFIRMED, order.getStatut());
        when(orders.findByExternalOrderIdForUpdate(order.getExternalOrderId())).thenReturn(Optional.empty());
        handler.apply(event("DELIVERED"));
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void malformedEventsAreDiscardedWithoutDatabaseAccess() {
        DeliveryStatusChangedEvent valid = event("ASSIGNED");
        handler.apply(null);
        handler.apply(new DeliveryStatusChangedEvent(null, valid.eventType(), DELIVERY_ID, order.getExternalOrderId(), "ASSIGNED", valid.occurredAt()));
        handler.apply(new DeliveryStatusChangedEvent(valid.eventId(), "WRONG", DELIVERY_ID, order.getExternalOrderId(), "ASSIGNED", valid.occurredAt()));
        handler.apply(new DeliveryStatusChangedEvent(valid.eventId(), valid.eventType(), null, order.getExternalOrderId(), "ASSIGNED", valid.occurredAt()));
        handler.apply(new DeliveryStatusChangedEvent(valid.eventId(), valid.eventType(), DELIVERY_ID, null, "ASSIGNED", valid.occurredAt()));
        handler.apply(event("UNKNOWN"));
        handler.apply(new DeliveryStatusChangedEvent(valid.eventId(), valid.eventType(), DELIVERY_ID, order.getExternalOrderId(), "ASSIGNED", null));
        handler.apply(new DeliveryStatusChangedEvent(valid.eventId(), valid.eventType(), DELIVERY_ID, order.getExternalOrderId(), "ASSIGNED",
                OffsetDateTime.parse("2026-12-09T21:30:00+01:00")));
        verifyNoInteractions(orders);
    }

    @Test
    void incomingJsonUsesOnlyAgreedFieldsAndUtcTimestamp() {
        DeliveryStatusChangedEvent event = event("IN_TRANSIT");
        var converter = new OrderMessagingConfig().orderEventMessageConverter();
        var message = converter.toMessage(event, new org.springframework.amqp.core.MessageProperties());
        String json = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(json.contains("\"eventType\":\"DELIVERY_STATUS_CHANGED\""));
        assertTrue(json.contains("\"deliveryId\":\"550e8400-e29b-41d4-a716-446655440000\""));
        assertTrue(json.contains("\"orderId\":\"" + order.getExternalOrderId() + "\""));
        assertTrue(json.contains("2026-12-09T20:30:00Z"));
        message.getMessageProperties().getHeaders().put("__TypeId__", "com.ms4.delivery.events.DeliveryStatusChanged");
        message.getMessageProperties().setInferredArgumentType(DeliveryStatusChangedEvent.class);
        assertEquals(event, converter.fromMessage(message));
    }

    private DeliveryStatusChangedEvent event(String status) {
        return new DeliveryStatusChangedEvent(UUID.randomUUID(), DeliveryStatusChangedEvent.TYPE,
                DELIVERY_ID, order.getExternalOrderId(), status, OffsetDateTime.of(2026, 12, 9, 20, 30, 0, 0, ZoneOffset.UTC));
    }
}
