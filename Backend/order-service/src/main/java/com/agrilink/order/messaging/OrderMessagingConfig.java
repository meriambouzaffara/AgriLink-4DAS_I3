package com.agrilink.order.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "agrilink.messaging.enabled", havingValue = "true")
public class OrderMessagingConfig {
    public static final String EXCHANGE = "agrilink.ms3.orders.exchange";
    public static final String QUEUE = "agrilink.ms3.order-confirmed.queue";
    public static final String ROUTING_KEY = "order.confirmed";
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
                                         TopicExchange orderExchange) {
        return BindingBuilder.bind(orderConfirmedQueue).to(orderExchange).with(ROUTING_KEY);
    }

    @Bean
    public MessageConverter orderEventMessageConverter() {
        return new JacksonJsonMessageConverter("com.agrilink.order.messaging");
    }
}
