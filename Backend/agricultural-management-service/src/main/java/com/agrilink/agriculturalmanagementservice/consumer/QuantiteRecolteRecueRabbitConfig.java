package com.agrilink.agriculturalmanagementservice.consumer;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.Map;

@Configuration
public class QuantiteRecolteRecueRabbitConfig {

    public static final String QUEUE = "quantiteRecolteRecueQueue";
    public static final String DEAD_LETTER_EXCHANGE = "quantiteRecolteRecue.dlx";
    public static final String DEAD_LETTER_QUEUE = "quantiteRecolteRecue.dlq";
    public static final String DEAD_LETTER_ROUTING_KEY = "quantiteRecolteRecue.failed";

    @Bean
    Queue recolteRecueQueue() {
        return new Queue(QUEUE, true, false, false, Map.of(
                "x-dead-letter-exchange", DEAD_LETTER_EXCHANGE,
                "x-dead-letter-routing-key", DEAD_LETTER_ROUTING_KEY
        ));
    }

    @Bean
    DirectExchange recolteRecueDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue recolteRecueDeadLetterQueue() {
        return new Queue(DEAD_LETTER_QUEUE, true);
    }

    @Bean
    Binding recolteRecueDeadLetterBinding(
            @Qualifier("recolteRecueDeadLetterQueue") Queue deadLetterQueue,
            @Qualifier("recolteRecueDeadLetterExchange") DirectExchange deadLetterExchange
    ) {
        return BindingBuilder.bind(deadLetterQueue)
                .to(deadLetterExchange)
                .with(DEAD_LETTER_ROUTING_KEY);
    }
}
