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
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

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
        assertEquals(new BigDecimal("10.000"), event.totalAmount());
        assertEquals(101L, event.lines().get(0).productId());
        assertFalse(event.syntheticDemo());

        MessageConverter converter = new OrderMessagingConfig().orderEventMessageConverter();
        Message message = converter.toMessage(event, new MessageProperties());
        assertEquals("application/json", message.getMessageProperties().getContentType());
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

        verify(rabbit).convertAndSend(OrderMessagingConfig.EXCHANGE, OrderMessagingConfig.ROUTING_KEY, event);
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
                .when(rabbit).convertAndSend(OrderMessagingConfig.EXCHANGE, OrderMessagingConfig.ROUTING_KEY, event);
        beginTransaction();
        publisher.scheduleAfterCommit(event);

        assertDoesNotThrow(() -> TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit));
        verify(rabbit).convertAndSend(OrderMessagingConfig.EXCHANGE, OrderMessagingConfig.ROUTING_KEY, event);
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
        verify(rabbit).convertAndSend(OrderMessagingConfig.EXCHANGE, OrderMessagingConfig.DEMO_ROUTING_KEY, demo);
        assertTrue(demo.syntheticDemo());
    }

    private void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }
}
