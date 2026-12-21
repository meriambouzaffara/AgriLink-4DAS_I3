package com.agrilink.delivery.producer;

import com.agrilink.delivery.config.BusinessRabbitMQConfig;
import com.agrilink.delivery.dto.event.DeliveryStatusChangedEvent;
import com.agrilink.delivery.event.DeliveryStatusChangedDomainEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Producer RabbitMQ métier publiant {@code DELIVERY_STATUS_CHANGED} vers MS3
 * exclusivement après validation et commit de la transaction base de données.
 */
@Service
@ConditionalOnProperty(prefix = "delivery.rabbitmq.business", name = "enabled", havingValue = "true")
public class DeliveryStatusChangedProducer {

    private static final Logger log = LoggerFactory.getLogger(DeliveryStatusChangedProducer.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final String deliveryExchange;
    private final String deliveryStatusRoutingKey;

    public DeliveryStatusChangedProducer(
            RabbitTemplate rabbitTemplate,
            @Qualifier(BusinessRabbitMQConfig.BUSINESS_OBJECT_MAPPER_BEAN) ObjectMapper objectMapper,
            @Value("${delivery.rabbitmq.business.delivery-exchange:agrilink.ms4.delivery.exchange}") String deliveryExchange,
            @Value("${delivery.rabbitmq.business.delivery-status-routing-key:delivery.status.changed}") String deliveryStatusRoutingKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.deliveryExchange = deliveryExchange;
        this.deliveryStatusRoutingKey = deliveryStatusRoutingKey;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDeliveryStatusChanged(DeliveryStatusChangedDomainEvent domainEvent) {
        publishDeliveryStatusChanged(domainEvent);
    }

    public void publishDeliveryStatusChanged(DeliveryStatusChangedDomainEvent domainEvent) {
        if (domainEvent == null) {
            return;
        }

        DeliveryStatusChangedEvent payload = DeliveryStatusChangedEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType(DeliveryStatusChangedEvent.EVENT_TYPE)
                .deliveryId(domainEvent.deliveryId())
                .orderId(domainEvent.orderId())
                .status(domainEvent.status())
                .occurredAt(domainEvent.occurredAt())
                .build();

        try {
            byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());

            Message message = new Message(jsonBytes, properties);
            rabbitTemplate.send(deliveryExchange, deliveryStatusRoutingKey, message);

            log.info(
                    "Événement {} publié vers [{} / {}] : eventId={}, deliveryId={}, orderId={}, status={}",
                    DeliveryStatusChangedEvent.EVENT_TYPE,
                    deliveryExchange,
                    deliveryStatusRoutingKey,
                    payload.getEventId(),
                    payload.getDeliveryId(),
                    payload.getOrderId(),
                    payload.getStatus()
            );
        } catch (JsonProcessingException ex) {
            log.error(
                    "Erreur de sérialisation JSON de l'événement {} pour deliveryId={} orderId={}",
                    DeliveryStatusChangedEvent.EVENT_TYPE,
                    domainEvent.deliveryId(),
                    domainEvent.orderId(),
                    ex
            );
        } catch (AmqpException ex) {
            // La transaction MySQL est déjà commitée ; sans outbox transactionnel, l'échec broker est journalisé.
            log.error(
                    "Échec de publication RabbitMQ pour l'événement {} après commit (deliveryId={}, orderId={}, status={})",
                    DeliveryStatusChangedEvent.EVENT_TYPE,
                    domainEvent.deliveryId(),
                    domainEvent.orderId(),
                    domainEvent.status(),
                    ex
            );
        }
    }
}
