package com.agrilink.delivery.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ métier opt-in pour l'intégration asynchrone MS3 <-> MS4.
 * Isolée de {@link RabbitMQConfig} afin de préserver la queue technique de connectivité {@code deliveryTestQueue}.
 */
@Configuration
@ConditionalOnProperty(prefix = "delivery.rabbitmq.business", name = "enabled", havingValue = "true")
public class BusinessRabbitMQConfig {

    public static final String BUSINESS_OBJECT_MAPPER_BEAN = "businessRabbitObjectMapper";

    @Value("${delivery.rabbitmq.business.orders-exchange:agrilink.ms3.orders.exchange}")
    private String ordersExchangeName;

    @Value("${delivery.rabbitmq.business.order-confirmed-routing-key:order.confirmed}")
    private String orderConfirmedRoutingKey;

    @Value("${delivery.rabbitmq.business.order-confirmed-queue:agrilink.ms4.order-confirmed.queue}")
    private String orderConfirmedQueueName;

    @Value("${delivery.rabbitmq.business.delivery-exchange:agrilink.ms4.delivery.exchange}")
    private String deliveryExchangeName;

    @Value("${delivery.rabbitmq.business.delivery-status-routing-key:delivery.status.changed}")
    private String deliveryStatusRoutingKey;

    @Value("${delivery.rabbitmq.business.ms3-delivery-status-queue:agrilink.ms3.delivery-status.queue}")
    private String ms3DeliveryStatusQueueName;

    @Bean
    public TopicExchange ms3OrdersExchange() {
        return ExchangeBuilder.topicExchange(ordersExchangeName)
                .durable(true)
                .build();
    }

    @Bean
    public Queue orderConfirmedQueue() {
        return QueueBuilder.durable(orderConfirmedQueueName).build();
    }

    @Bean
    public Binding orderConfirmedBinding(
            @Qualifier("orderConfirmedQueue") Queue orderConfirmedQueue,
            @Qualifier("ms3OrdersExchange") TopicExchange ms3OrdersExchange) {
        return BindingBuilder.bind(orderConfirmedQueue)
                .to(ms3OrdersExchange)
                .with(orderConfirmedRoutingKey);
    }

    @Bean
    public TopicExchange ms4DeliveryExchange() {
        return ExchangeBuilder.topicExchange(deliveryExchangeName)
                .durable(true)
                .build();
    }

    @Bean
    public Queue ms3DeliveryStatusQueue() {
        return QueueBuilder.durable(ms3DeliveryStatusQueueName).build();
    }

    @Bean
    public Binding deliveryStatusChangedBinding(
            @Qualifier("ms3DeliveryStatusQueue") Queue ms3DeliveryStatusQueue,
            @Qualifier("ms4DeliveryExchange") TopicExchange ms4DeliveryExchange) {
        return BindingBuilder.bind(ms3DeliveryStatusQueue)
                .to(ms4DeliveryExchange)
                .with(deliveryStatusRoutingKey);
    }

    /**
     * ObjectMapper dédié aux événements JSON métier (ISO-8601 UTC sans timestamps numériques ni headers TypeId).
     */
    @Bean(name = BUSINESS_OBJECT_MAPPER_BEAN)
    public ObjectMapper businessRabbitObjectMapper() {
        return createBusinessObjectMapper();
    }

    public static ObjectMapper createBusinessObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper;
    }
}
