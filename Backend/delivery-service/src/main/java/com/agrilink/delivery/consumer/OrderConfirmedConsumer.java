package com.agrilink.delivery.consumer;

import com.agrilink.delivery.config.BusinessRabbitMQConfig;
import com.agrilink.delivery.dto.event.OrderConfirmedEvent;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.exception.DuplicateDeliveryException;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.InvalidDeliveryStatusException;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.service.DeliveryService;
import com.agrilink.delivery.service.ExpectedDeliveryDateCalculator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.UUID;

/**
 * Consumer RabbitMQ métier traitant les événements {@code ORDER_CONFIRMED} émis par MS3.
 * Rejette sans remise en file les payloads invalides et gère l'idempotence sur {@code orderId}.
 */
@Service
@ConditionalOnProperty(prefix = "delivery.rabbitmq.business", name = "enabled", havingValue = "true")
public class OrderConfirmedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmedConsumer.class);
    private static final String EXPECTED_EVENT_TYPE = "ORDER_CONFIRMED";
    private static final int MAX_ADDRESS_LENGTH = 255;

    private final ObjectMapper objectMapper;
    private final DeliveryRepository deliveryRepository;
    private final DeliveryService deliveryService;
    private final ExpectedDeliveryDateCalculator expectedDeliveryDateCalculator;

    public OrderConfirmedConsumer(
            @Qualifier(BusinessRabbitMQConfig.BUSINESS_OBJECT_MAPPER_BEAN) ObjectMapper objectMapper,
            DeliveryRepository deliveryRepository,
            DeliveryService deliveryService,
            ExpectedDeliveryDateCalculator expectedDeliveryDateCalculator) {
        this.objectMapper = objectMapper;
        this.deliveryRepository = deliveryRepository;
        this.deliveryService = deliveryService;
        this.expectedDeliveryDateCalculator = expectedDeliveryDateCalculator;
    }

    @RabbitListener(queues = "${delivery.rabbitmq.business.order-confirmed-queue:agrilink.ms4.order-confirmed.queue}")
    public void handleOrderConfirmed(Message message) {
        if (message == null || message.getBody() == null || message.getBody().length == 0) {
            throw new AmqpRejectAndDontRequeueException("Message ORDER_CONFIRMED vide ou null");
        }

        OrderConfirmedEvent event = deserializeEvent(message.getBody());
        validateEventMetadata(event);

        UUID eventId = parseRequiredUuid(event.getEventId(), "eventId");
        UUID orderId = parseRequiredUuid(event.getOrderId(), "orderId");
        UUID clientId = parseRequiredUuid(event.getCustomerId(), "customerId");
        String validatedAddress = validateDeliveryAddress(event.getDeliveryAddress());

        if (deliveryRepository.existsByOrderId(orderId)) {
            log.info(
                    "Confirmation dupliquée ignorée (idempotence) : une livraison existe déjà pour orderId={}, eventId={}",
                    orderId,
                    eventId
            );
            return;
        }

        CreateDeliveryRequest request = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress(validatedAddress)
                .expectedDeliveryDate(expectedDeliveryDateCalculator.calculateDefaultExpectedDeliveryDate())
                .build();

        try {
            deliveryService.createDelivery(request);
            log.info(
                    "Livraison créée depuis ORDER_CONFIRMED : eventId={}, orderId={}, clientId={}",
                    eventId,
                    orderId,
                    clientId
            );
        } catch (DuplicateDeliveryException ex) {
            log.info(
                    "Doublon concurrent intercepté (idempotence) pour orderId={}, eventId={} : {}",
                    orderId,
                    eventId,
                    ex.getMessage()
            );
        } catch (DataIntegrityViolationException ex) {
            if (deliveryRepository.existsByOrderId(orderId)) {
                log.info(
                        "Contrainte unique order_id atteinte en concurrence (idempotence) pour orderId={}, eventId={}",
                        orderId,
                        eventId
                );
                return;
            }
            throw new AmqpRejectAndDontRequeueException(
                    "Violation permanente d'intégrité des données pour orderId=" + orderId,
                    ex
            );
        } catch (InvalidDeliveryStatusException | InvalidDeliveryOperationException ex) {
            throw new AmqpRejectAndDontRequeueException(
                    "Données métier invalides pour ORDER_CONFIRMED orderId=" + orderId + " : " + ex.getMessage(),
                    ex
            );
        } catch (TransientDataAccessException ex) {
            log.error(
                    "Erreur d'infrastructure transitoire lors du traitement ORDER_CONFIRMED orderId={}, eventId={}",
                    orderId,
                    eventId,
                    ex
            );
            throw ex;
        }
    }

    private OrderConfirmedEvent deserializeEvent(byte[] body) {
        try {
            return objectMapper.readValue(body, OrderConfirmedEvent.class);
        } catch (IOException ex) {
            throw new AmqpRejectAndDontRequeueException("Payload JSON ORDER_CONFIRMED invalide", ex);
        }
    }

    private void validateEventMetadata(OrderConfirmedEvent event) {
        if (event == null) {
            throw new AmqpRejectAndDontRequeueException("Événement ORDER_CONFIRMED null");
        }
        if (!EXPECTED_EVENT_TYPE.equals(event.getEventType())) {
            throw new AmqpRejectAndDontRequeueException(
                    "Type d'événement non supporté : " + event.getEventType()
            );
        }
        if (Boolean.TRUE.equals(event.getSyntheticDemo())) {
            log.warn("Événement ORDER_CONFIRMED syntheticDemo=true rejeté sans créer de livraison (orderId={})", event.getOrderId());
            throw new AmqpRejectAndDontRequeueException("Événement syntheticDemo=true rejeté");
        }
    }

    private UUID parseRequiredUuid(String rawValue, String fieldName) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new AmqpRejectAndDontRequeueException("Champ UUID obligatoire manquant : " + fieldName);
        }
        try {
            return UUID.fromString(rawValue.trim());
        } catch (IllegalArgumentException ex) {
            throw new AmqpRejectAndDontRequeueException(
                    "Identifiant UUID invalide pour '" + fieldName + "' : " + rawValue,
                    ex
            );
        }
    }

    private String validateDeliveryAddress(String deliveryAddress) {
        if (deliveryAddress == null || deliveryAddress.isBlank()) {
            throw new AmqpRejectAndDontRequeueException("L'adresse de livraison est obligatoire");
        }
        String trimmed = deliveryAddress.trim();
        if (trimmed.length() > MAX_ADDRESS_LENGTH) {
            throw new AmqpRejectAndDontRequeueException(
                    "L'adresse de livraison dépasse " + MAX_ADDRESS_LENGTH + " caractères"
            );
        }
        return trimmed;
    }
}
