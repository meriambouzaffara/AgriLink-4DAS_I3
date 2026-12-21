package com.agrilink.agriculturalmanagementservice.producer;

import com.agrilink.agriculturalmanagementservice.config.RabbitMQConfig;
import com.agrilink.agriculturalmanagementservice.event.RecolteEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class RecolteEventProducer {

    private static final Logger log = LoggerFactory.getLogger(RecolteEventProducer.class);
    private static final long CONFIRM_TIMEOUT_SECONDS = 5L;

    private final RabbitTemplate rabbitTemplate;

    @Value("${agrilink.rabbitmq.exchange:" + RabbitMQConfig.EXCHANGE_NAME + "}")
    private String exchangeName = RabbitMQConfig.EXCHANGE_NAME;

    @Value("${agrilink.rabbitmq.routing-key:" + RabbitMQConfig.ROUTING_KEY_RECOLTE_DECLARED + "}")
    private String routingKey = RabbitMQConfig.ROUTING_KEY_RECOLTE_DECLARED;

    public RecolteEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publierRecolteDeclared(RecolteEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("L'événement RecolteEvent ne peut pas être null");
        }

        CorrelationData correlationData = new CorrelationData(event.getEventId());

        try {
            rabbitTemplate.convertAndSend(
                    exchangeName,
                    routingKey,
                    event,
                    message -> {
                        message.getMessageProperties().setMessageId(event.getEventId());
                        message.getMessageProperties().setType(event.getEventType());
                        return message;
                    },
                    correlationData
            );

            CorrelationData.Confirm confirm = correlationData.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!confirm.ack()) {
                throw new AmqpException("Broker RabbitMQ a refusé (NACK) l'événement " + event.getEventId()
                        + " : " + confirm.reason());
            }
            if (correlationData.getReturned() != null) {
                throw new AmqpException("Événement " + event.getEventId() + " non routé par RabbitMQ : "
                        + correlationData.getReturned().getReplyText());
            }

            log.info("[MS2 RabbitMQ] Événement RecolteDeclared publié avec succès (eventId={}, recolteId={}, exchange={}, routingKey={})",
                    event.getEventId(), event.getRecolteId(), exchangeName, routingKey);
        } catch (AmqpException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Interruption lors de l'attente de confirmation RabbitMQ pour l'événement " + event.getEventId(), ex);
        } catch (Exception ex) {
            throw new AmqpException("Échec de publication RabbitMQ pour l'événement " + event.getEventId()
                    + " (" + ex.getClass().getSimpleName() + ": " + ex.getMessage() + ")", ex);
        }
    }
}
