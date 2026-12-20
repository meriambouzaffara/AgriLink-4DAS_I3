package com.agrilink.order.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
@ConditionalOnProperty(name = "agrilink.messaging.enabled", havingValue = "true")
public class OrderMessagingConfig {
    public static final String EXCHANGE = "agrilink.ms3.orders.exchange";
    public static final String QUEUE = "agrilink.ms4.order-confirmed.queue";
    public static final String ROUTING_KEY = "order.confirmed";
    public static final String DELIVERY_EXCHANGE = "agrilink.ms4.delivery.exchange";
    public static final String DELIVERY_QUEUE = "agrilink.ms3.delivery-status.queue";
    public static final String DELIVERY_ROUTING_KEY = "delivery.status.changed";
    public static final String DEMO_QUEUE = "agrilink.ms3.order-confirmed.demo.queue";
    public static final String DEMO_ROUTING_KEY = "order.confirmed.demo";

    @Bean
    public TopicExchange orderExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue orderConfirmedQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    public Binding orderConfirmedBinding(@Qualifier("orderConfirmedQueue") Queue orderConfirmedQueue,
                                         @Qualifier("orderExchange") TopicExchange orderExchange) {
        return BindingBuilder.bind(orderConfirmedQueue).to(orderExchange).with(ROUTING_KEY);
    }

    @Bean
    public TopicExchange deliveryExchange() {
        return new TopicExchange(DELIVERY_EXCHANGE, true, false);
    }

    @Bean
    public Queue deliveryStatusQueue() {
        return new Queue(DELIVERY_QUEUE, true);
    }

    @Bean
    public Binding deliveryStatusBinding(@Qualifier("deliveryStatusQueue") Queue deliveryStatusQueue,
                                         @Qualifier("deliveryExchange") TopicExchange deliveryExchange) {
        return BindingBuilder.bind(deliveryStatusQueue).to(deliveryExchange).with(DELIVERY_ROUTING_KEY);
    }

    @Bean
    public MessageConverter orderEventMessageConverter() {
        return new JacksonJsonMessageConverter("com.agrilink.order.messaging");
    }
}
