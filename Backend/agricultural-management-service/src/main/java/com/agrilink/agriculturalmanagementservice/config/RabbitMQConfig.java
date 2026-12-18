package com.agrilink.agriculturalmanagementservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.JacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    public static final String EXCHANGE_NAME = "agrilink.exchange";
    public static final String ROUTING_KEY_RECOLTE_DECLARED = "recolte.declared";
    public static final String QUEUE_RECOLTE_DECLARED = "recolte.declared.queue";
    public static final String CERTIFICATION_QUEUE = "certificationQueue";
    public static final String DLX_EXCHANGE_NAME = "agrilink.dlx.exchange";
    public static final String DLQ_RECOLTE_DECLARED = "recolte.declared.dlq";
    public static final String DLQ_ROUTING_KEY_RECOLTE_DECLARED = "recolte.declared.dlq";
    public static final String CERTIFICATION_QUEUE = "certificationQueue";

    @Value("${agrilink.rabbitmq.exchange:" + EXCHANGE_NAME + "}")
    private String exchangeName;

    @Value("${agrilink.rabbitmq.routing-key:" + ROUTING_KEY_RECOLTE_DECLARED + "}")
    private String routingKey;

    @Value("${agrilink.rabbitmq.queue:" + QUEUE_RECOLTE_DECLARED + "}")
    private String queueName;

    @Value("${agrilink.rabbitmq.dlx-exchange:" + DLX_EXCHANGE_NAME + "}")
    private String dlxExchangeName;

    @Value("${agrilink.rabbitmq.dlq:" + DLQ_RECOLTE_DECLARED + "}")
    private String dlqName;

    @Value("${agrilink.rabbitmq.dlq-routing-key:" + DLQ_ROUTING_KEY_RECOLTE_DECLARED + "}")
    private String dlqRoutingKey;

    @Bean
    public TopicExchange agrilinkExchange() {
        return new TopicExchange(exchangeName, true, false);
    }

    @Bean
    public DirectExchange agrilinkDlxExchange() {
        return new DirectExchange(dlxExchangeName, true, false);
    }

    @Bean
    public Queue recolteDeclaredQueue() {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", dlxExchangeName)
                .withArgument("x-dead-letter-routing-key", dlqRoutingKey)
                .build();
    }

    @Bean
    public Queue recolteDeclaredDlq() {
        return QueueBuilder.durable(dlqName).build();
    }

    // MS2 consomme les notifications texte publiées par MS6 dans cette file durable.
    @Bean
    public Queue certificationQueue() {
        return QueueBuilder.durable(CERTIFICATION_QUEUE).build();
    }

    // Le convertisseur simple conserve le message envoyé par MS6 comme String.
    @Bean
    public SimpleRabbitListenerContainerFactory certificationListenerFactory(
            ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(new SimpleMessageConverter());
        return factory;
    }

    @Bean
    public Queue certificationQueue() {
        return QueueBuilder.durable(CERTIFICATION_QUEUE).build();
    }

    @Bean
    public Binding recolteDeclaredBinding() {
        return BindingBuilder.bind(recolteDeclaredQueue())
                .to(agrilinkExchange())
                .with(routingKey);
    }

    @Bean
    public Binding recolteDeclaredDlqBinding() {
        return BindingBuilder.bind(recolteDeclaredDlq())
                .to(agrilinkDlxExchange())
                .with(dlqRoutingKey);
    }

    @Bean
    public MessageConverter jacksonJsonMessageConverter() {
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        converter.setTypePrecedence(JacksonJavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin rabbitAdmin = new RabbitAdmin(connectionFactory);
        rabbitAdmin.setIgnoreDeclarationExceptions(true);
        return rabbitAdmin;
    }

    @Bean
    public RabbitTemplateCustomizer rabbitTemplateCustomizer() {
        return rabbitTemplate -> {
            rabbitTemplate.setMandatory(true);
            rabbitTemplate.setConfirmCallback((correlationData, ack, cause) -> {
                String id = correlationData != null ? correlationData.getId() : "N/A";
                if (ack) {
                    log.debug("[MS2 RabbitMQ] Confirmation broker ACK reçue pour correlationId={}", id);
                } else {
                    log.error("[MS2 RabbitMQ] Confirmation broker NACK pour correlationId={}, cause={}", id, cause);
                }
            });
            rabbitTemplate.setReturnsCallback(returned -> log.error(
                    "[MS2 RabbitMQ] Message retourné non routé : exchange={}, routingKey={}, replyCode={}, replyText={}",
                    returned.getExchange(),
                    returned.getRoutingKey(),
                    returned.getReplyCode(),
                    returned.getReplyText()
            ));
        };
    }
}
