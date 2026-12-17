package com.agrilink.agriculturalmanagementservice.consumer;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QuantiteRecolteRecueRabbitConfig {

    public static final String QUEUE = "quantiteRecolteRecueQueue";

    @Bean
    Queue recolteRecueQueue() {
        return new Queue(QUEUE, true);
    }
}
