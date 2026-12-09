package com.agrilink.order.messaging;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderItem;
import com.agrilink.order.entity.OrderStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.nio.charset.StandardCharsets;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderMessagingTests {
    @AfterEach
    void clearTransactionContext() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void confirmedEventContainsImmutableOrderSnapshotAndJsonRoundTrips() {
        Order order = new Order();
        order.setId(42L);
        order.setClientId(12L);
        order.setDeliveryAddress("Tunis, Tunisia");
        order.setStatut(OrderStatus.CONFIRMED);
        order.setMontantTotal(new BigDecimal("10.000"));
        OrderItem item = new OrderItem();
        item.setProduitId(101L);
        item.setQuantite(new BigDecimal("2.000"));
        item.setPrixUnitaire(new BigDecimal("5.000"));
        order.getLignes().add(item);

        OrderConfirmedEvent event = OrderConfirmedEvent.from(order);
        assertNotNull(event.eventId());
        assertEquals(OrderConfirmedEvent.TYPE, event.eventType());
        assertEquals(42L, event.orderId());
        assertEquals(12L, event.customerId());
        assertEquals("Tunis, Tunisia", event.deliveryAddress());
        assertEquals(ZoneOffset.UTC, event.confirmedAt().getOffset());
        assertEquals(new BigDecimal("10.000"), event.totalAmount());
        assertEquals(101L, event.lines().get(0).productId());
        assertFalse(event.syntheticDemo());

        MessageConverter converter = new OrderMessagingConfig().orderEventMessageConverter();
        Message message = converter.toMessage(event, new MessageProperties());
        assertEquals("application/json", message.getMessageProperties().getContentType());
        String json = new String(message.getBody(), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"deliveryAddress\":\"Tunis, Tunisia\""));
        assertTrue(json.contains("\"orderId\":42"));
        assertTrue(json.contains("\"confirmedAt\":"));
        OrderConfirmedEvent decoded = assertInstanceOf(OrderConfirmedEvent.class, converter.fromMessage(message));
        assertEquals(event, decoded);
    }

    @Test
    void dedicatedProductionQueueIsDurableAndBoundToExpectedRoute() {
        OrderMessagingConfig config = new OrderMessagingConfig();
        assertTrue(config.orderExchange().isDurable());
        assertTrue(config.orderConfirmedQueue().isDurable());
        Binding binding = config.orderConfirmedBinding(config.orderConfirmedQueue(), config.orderExchange());
        assertEquals(OrderMessagingConfig.QUEUE, binding.getDestination());
        assertEquals(OrderMessagingConfig.EXCHANGE, binding.getExchange());
        assertEquals(OrderMessagingConfig.ROUTING_KEY, binding.getRoutingKey());
        assertEquals("agrilink.ms4.order-confirmed.queue", OrderMessagingConfig.QUEUE);
        assertTrue(config.deliveryExchange().isDurable());
        assertTrue(config.deliveryStatusQueue().isDurable());
        Binding incoming = config.deliveryStatusBinding(config.deliveryStatusQueue(), config.deliveryExchange());
        assertEquals("agrilink.ms4.delivery.exchange", incoming.getExchange());
        assertEquals("agrilink.ms3.delivery-status.queue", incoming.getDestination());
        assertEquals("delivery.status.changed", incoming.getRoutingKey());
    }

    @Test
    void publishIsDeferredUntilSuccessfulCommit() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OrderConfirmedPublisher publisher = new OrderConfirmedPublisher(rabbit, true);
        OrderConfirmedEvent event = OrderConfirmedEvent.demoSample();
        beginTransaction();

        publisher.scheduleAfterCommit(event);
        verifyNoInteractions(rabbit);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(rabbit).convertAndSend(eq(OrderMessagingConfig.EXCHANGE), eq(OrderMessagingConfig.ROUTING_KEY),
                eq(event), any(MessagePostProcessor.class));
    }

    @Test
    void rollbackDoesNotPublish() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OrderConfirmedPublisher publisher = new OrderConfirmedPublisher(rabbit, true);
        beginTransaction();
        publisher.scheduleAfterCommit(OrderConfirmedEvent.demoSample());

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(rabbit);
    }

    @Test
    void publicationFailureAfterCommitIsLoggedWithoutReversingCommittedOrder() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OrderConfirmedPublisher publisher = new OrderConfirmedPublisher(rabbit, true);
        OrderConfirmedEvent event = OrderConfirmedEvent.demoSample();
        doThrow(new IllegalStateException("broker unavailable"))
                .when(rabbit).convertAndSend(eq(OrderMessagingConfig.EXCHANGE), eq(OrderMessagingConfig.ROUTING_KEY),
                        eq(event), any(MessagePostProcessor.class));
        beginTransaction();
        publisher.scheduleAfterCommit(event);

        assertDoesNotThrow(() -> TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit));
        verify(rabbit).convertAndSend(eq(OrderMessagingConfig.EXCHANGE), eq(OrderMessagingConfig.ROUTING_KEY),
                eq(event), any(MessagePostProcessor.class));
    }

    @Test
    void disabledMessagingDoesNotRequireBrokerOrTransaction() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        new OrderConfirmedPublisher(rabbit, false).scheduleAfterCommit(OrderConfirmedEvent.demoSample());
        verifyNoInteractions(rabbit);
    }

    @Test
    void enabledMessagingRequiresTransactionAndDemoUsesSeparateRoute() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OrderConfirmedPublisher publisher = new OrderConfirmedPublisher(rabbit, true);
        OrderConfirmedEvent demo = OrderConfirmedEvent.demoSample();
        assertThrows(IllegalStateException.class, () -> publisher.scheduleAfterCommit(demo));
        publisher.publishSyntheticDemo(demo);
        ArgumentCaptor<MessagePostProcessor> processor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbit).convertAndSend(eq(OrderMessagingConfig.EXCHANGE), eq(OrderMessagingConfig.DEMO_ROUTING_KEY),
                eq(demo), processor.capture());
        Message converted = new OrderMessagingConfig().orderEventMessageConverter()
                .toMessage(demo, new MessageProperties());
        processor.getValue().postProcessMessage(converted);
        assertFalse(converted.getMessageProperties().getHeaders().containsKey("__TypeId__"));
        assertTrue(demo.syntheticDemo());
    }

    private void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }
}
