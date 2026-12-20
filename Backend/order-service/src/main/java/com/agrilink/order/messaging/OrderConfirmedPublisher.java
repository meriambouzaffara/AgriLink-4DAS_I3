package com.agrilink.order.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class OrderConfirmedPublisher {
    private static final Logger log = LoggerFactory.getLogger(OrderConfirmedPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final boolean enabled;

    public OrderConfirmedPublisher(RabbitTemplate rabbitTemplate,
                                   @Value("${agrilink.messaging.enabled:false}") boolean enabled) {
        this.rabbitTemplate = rabbitTemplate;
        this.enabled = enabled;
        if (!enabled) log.info("MS3 order events are disabled; activate the rabbitmq profile to publish them");
    }

    public void scheduleAfterCommit(OrderConfirmedEvent event) {
        if (!enabled) return;
        if (event == null || event.syntheticDemo() || event.orderId() == null || event.customerId() == null)
            throw new IllegalArgumentException("Only real orders with verified external UUIDs use the business route");
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || !TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Order event publication requires an active transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    send(event, OrderMessagingConfig.ROUTING_KEY);
                } catch (RuntimeException failure) {
                    // The order is already committed; failure cannot roll it back.
                    log.error("Order event publication failed: eventId={}, orderId={}",
                            event.eventId(), event.orderId(), failure);
                }
            }
        });
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Only the explicitly enabled demonstration runner calls this without an order transaction. */
    public void publishSyntheticDemo(OrderConfirmedEvent event) {
        if (!enabled || !event.syntheticDemo()) {
            throw new IllegalStateException("Synthetic publication requires enabled messaging and a demo event");
        }
        send(event, OrderMessagingConfig.DEMO_ROUTING_KEY);
    }

    private void send(OrderConfirmedEvent event, String routingKey) {
        rabbitTemplate.convertAndSend(OrderMessagingConfig.EXCHANGE, routingKey, event, message -> {
            message.getMessageProperties().getHeaders().remove("__TypeId__");
            message.getMessageProperties().getHeaders().remove("__ContentTypeId__");
            message.getMessageProperties().getHeaders().remove("__KeyTypeId__");
            return message;
        });
        log.info("Order event handed to RabbitMQ: eventId={}, orderId={}, routingKey={}, syntheticDemo={}",
                event.eventId(), event.orderId(), routingKey, event.syntheticDemo());
    }
}
