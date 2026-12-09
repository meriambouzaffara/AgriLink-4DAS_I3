package com.agrilink.order.messaging.demo;

import com.agrilink.order.messaging.OrderConfirmedEvent;
import com.agrilink.order.messaging.OrderConfirmedPublisher;
import com.agrilink.order.messaging.OrderMessagingConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Explicitly opt-in synthetic event; no customer order or database row is changed. */
@Configuration
@EnableRabbit
@Profile("rabbitmq & rabbitmq-demo")
public class OrderMessagingDemoConfig {
    private static final Logger log = LoggerFactory.getLogger(OrderMessagingDemoConfig.class);

    @Bean
    Queue orderConfirmedDemoQueue() {
        return new Queue(OrderMessagingConfig.DEMO_QUEUE, true);
    }

    @Bean
    Binding orderConfirmedDemoBinding(@Qualifier("orderConfirmedDemoQueue") Queue orderConfirmedDemoQueue,
                                      TopicExchange orderExchange) {
        return BindingBuilder.bind(orderConfirmedDemoQueue).to(orderExchange)
                .with(OrderMessagingConfig.DEMO_ROUTING_KEY);
    }

    @Bean
    CommandLineRunner publishSyntheticOrderConfirmed(OrderConfirmedPublisher publisher) {
        return args -> {
            OrderConfirmedEvent event = OrderConfirmedEvent.demoSample();
            publisher.publishSyntheticDemo(event);
            log.info("Synthetic MS3 order event published: eventId={}, orderId={}",
                    event.eventId(), event.orderId());
        };
    }
}
