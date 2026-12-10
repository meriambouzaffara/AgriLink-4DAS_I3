package com.agrilink.usermanagementservice.producer;

import com.agrilink.usermanagementservice.config.RabbitMQConfig;
import com.agrilink.usermanagementservice.dto.event.AgriculteurStatusEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Producteur RabbitMQ publiant les changements de statut des agriculteurs vers MS2.
 */
@Service
public class AgriculteurEventProducer {

    private static final Logger log = LoggerFactory.getLogger(AgriculteurEventProducer.class);
    public static final String ROUTING_KEY_AGRICULTEUR_STATUS = "agriculteur.status.changed";

    private final RabbitTemplate rabbitTemplate;

    @Value("${agrilink.rabbitmq.exchange:" + RabbitMQConfig.EXCHANGE_NAME + "}")
    private String exchangeName;

    @Value("${agrilink.rabbitmq.agriculteur-status-routing-key:" + ROUTING_KEY_AGRICULTEUR_STATUS + "}")
    private String routingKey;

    public AgriculteurEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishAgriculteurStatusChanged(String keycloakId, boolean active) {
        UUID agriculteurId;
        try {
            agriculteurId = UUID.fromString(keycloakId);
        } catch (IllegalArgumentException ex) {
            log.error("[MS1 RabbitMQ] keycloakId invalide pour publication d'evenement agriculteur : {}", keycloakId, ex);
            return;
        }

        AgriculteurStatusEvent event = new AgriculteurStatusEvent(
                UUID.randomUUID().toString(),
                agriculteurId,
                active,
                LocalDateTime.now()
        );

        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, event);
            log.info("[MS1 RabbitMQ] Evenement AgriculteurStatusEvent publie (eventId={}, agriculteurId={}, active={}, exchange={}, routingKey={})",
                    event.eventId(), agriculteurId, active, exchangeName, routingKey);
        } catch (Exception ex) {
            log.error("[MS1 RabbitMQ] Echec de publication AgriculteurStatusEvent (agriculteurId={}, active={}) : {}",
                    agriculteurId, active, ex.getMessage(), ex);
        }
    }
}
