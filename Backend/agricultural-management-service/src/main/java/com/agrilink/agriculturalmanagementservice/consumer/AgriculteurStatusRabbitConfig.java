package com.agrilink.agriculturalmanagementservice.consumer;

import com.agrilink.agriculturalmanagementservice.config.RabbitMQConfig;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgriculteurStatusRabbitConfig {

    public static final String QUEUE = "ms2.agriculteur.status.queue";
    public static final String ROUTING_KEY = "agriculteur.status.changed";
    public static final String DLQ = "ms2.agriculteur.status.dlq";
    public static final String DLQ_ROUTING_KEY = "ms2.agriculteur.status.dlq";

    @Value("${agrilink.rabbitmq.agriculteur-status-queue:" + QUEUE + "}")
    private String queueName;

    @Value("${agrilink.rabbitmq.agriculteur-status-routing-key:" + ROUTING_KEY + "}")
    private String routingKey;

    @Value("${agrilink.rabbitmq.agriculteur-status-dlq:" + DLQ + "}")
    private String dlqName;

    @Bean
    public Queue agriculteurStatusQueue() {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", RabbitMQConfig.DLX_EXCHANGE_NAME)
                .withArgument("x-dead-letter-routing-key", DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue agriculteurStatusDlq() {
        return QueueBuilder.durable(dlqName).build();
    }

    @Bean
    public Binding agriculteurStatusBinding(
            @Qualifier("agriculteurStatusQueue") Queue agriculteurStatusQueue,
            @Qualifier("agrilinkExchange") TopicExchange agrilinkExchange) {
        return BindingBuilder.bind(agriculteurStatusQueue)
                .to(agrilinkExchange)
                .with(routingKey);
    }

    @Bean
    public Binding agriculteurStatusDlqBinding(
            @Qualifier("agriculteurStatusDlq") Queue agriculteurStatusDlq,
            @Qualifier("agrilinkDlxExchange") DirectExchange agrilinkDlxExchange) {
        return BindingBuilder.bind(agriculteurStatusDlq)
                .to(agrilinkDlxExchange)
                .with(DLQ_ROUTING_KEY);
    }
}
