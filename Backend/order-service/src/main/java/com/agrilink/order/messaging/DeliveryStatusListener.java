package com.agrilink.order.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "agrilink.messaging.enabled", havingValue = "true")
public class DeliveryStatusListener {
    private final DeliveryStatusHandler handler;

    public DeliveryStatusListener(DeliveryStatusHandler handler) {
        this.handler = handler;
    }

    @RabbitListener(queues = OrderMessagingConfig.DELIVERY_QUEUE)
    public void receive(DeliveryStatusChangedEvent event) {
        handler.apply(event);
    }
}
