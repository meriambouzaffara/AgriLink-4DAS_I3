package com.agrilink.order.messaging.demo;

import com.agrilink.order.messaging.OrderConfirmedEvent;
import com.agrilink.order.messaging.OrderMessagingConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** MS3-only demonstration consumer, not an MS4 integration. */
@Component
@Profile("rabbitmq & rabbitmq-demo")
public class OrderConfirmedDemoConsumer {
    private static final Logger log = LoggerFactory.getLogger(OrderConfirmedDemoConsumer.class);

    @RabbitListener(queues = OrderMessagingConfig.DEMO_QUEUE)
    public void receive(OrderConfirmedEvent event) {
        log.info("MS3 demo consumer received order event: eventId={}, orderId={}, customerId={}, lines={}, syntheticDemo={}",
                event.eventId(), event.orderId(), event.customerId(), event.lines().size(), event.syntheticDemo());
    }
}
