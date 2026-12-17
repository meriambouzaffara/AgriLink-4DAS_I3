package com.agrilink.cooperative.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String QUEUE = "quantiteRecolteRecueQueue";

    @Bean
    public Queue recolteRecueQueue() {
        return new Queue(QUEUE, true);
    }
}
