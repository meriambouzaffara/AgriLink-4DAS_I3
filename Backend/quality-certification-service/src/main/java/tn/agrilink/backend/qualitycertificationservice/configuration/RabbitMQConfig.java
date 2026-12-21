package tn.agrilink.backend.qualitycertificationservice.configuration;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.JacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String CERTIFICATION_QUEUE = "certificationQueue";

    public static final String EXCHANGE_NAME = "agrilink.exchange";
    public static final String ROUTING_KEY_RECOLTE_DECLARED = "recolte.declared";
    public static final String QUEUE_RECOLTE_DECLARED = "recolte.declared.queue";
    public static final String DLX_EXCHANGE_NAME = "agrilink.dlx.exchange";
    public static final String DLQ_RECOLTE_DECLARED = "recolte.declared.dlq";
    public static final String DLQ_ROUTING_KEY_RECOLTE_DECLARED = "recolte.declared.dlq";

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
    //la communication asynchrone entre ms6 et ms2
    public Queue certificationQueue() {
        return new Queue(CERTIFICATION_QUEUE, true);
    }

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
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin rabbitAdmin = new RabbitAdmin(connectionFactory);
        rabbitAdmin.setIgnoreDeclarationExceptions(true);
        return rabbitAdmin;
    }

    @Bean
    public RabbitListenerRetrySettingsCustomizer rabbitListenerRetrySettingsCustomizer() {
        return settings -> settings.getExceptionExcludes().add(AmqpRejectAndDontRequeueException.class);
    }

    @Bean
    public ContainerCustomizer<SimpleMessageListenerContainer> containerCustomizer(
            @Value("${spring.rabbitmq.listener.simple.retry.max-retries:3}") int maxRetries,
            @Value("${spring.rabbitmq.listener.simple.retry.initial-interval:1000ms}") java.time.Duration initialInterval,
            @Value("${spring.rabbitmq.listener.simple.retry.multiplier:2.0}") double multiplier,
            @Value("${spring.rabbitmq.listener.simple.retry.max-interval:5000ms}") java.time.Duration maxInterval) {
        return container -> {
            container.setDefaultRequeueRejected(false);
            container.setAdviceChain(
                    RetryInterceptorBuilder.stateless()
                            .maxRetries(maxRetries)
                            .backOffOptions(initialInterval.toMillis(), multiplier, maxInterval.toMillis())
                            .recoverer(new RejectAndDontRequeueRecoverer())
                            .build()
            );
        };
    }
}
