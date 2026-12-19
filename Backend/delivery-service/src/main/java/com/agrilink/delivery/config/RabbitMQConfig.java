package com.agrilink.delivery.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ pour les tests techniques asynchrones isolés de MS4.
 * Utilise une queue durable simple et l'exchange par défaut, conformément à la convention MS6.
 */
@Configuration
public class RabbitMQConfig {

    /**
     * Queue technique temporaire dédiée uniquement à la validation isolée de RabbitMQ dans MS4.
     */
    public static final String DELIVERY_TEST_QUEUE = "deliveryTestQueue";

    @Bean
    public Queue deliveryTestQueue() {
        return new Queue(DELIVERY_TEST_QUEUE, true);
    }
}
