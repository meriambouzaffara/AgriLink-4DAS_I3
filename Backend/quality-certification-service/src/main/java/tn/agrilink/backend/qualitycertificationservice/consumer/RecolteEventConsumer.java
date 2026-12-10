package tn.agrilink.backend.qualitycertificationservice.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import tn.agrilink.backend.qualitycertificationservice.configuration.RabbitMQConfig;
import tn.agrilink.backend.qualitycertificationservice.event.RecolteEvent;
import tn.agrilink.backend.qualitycertificationservice.services.SuiviRecolteQualiteService;

@Service
public class RecolteEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(RecolteEventConsumer.class);
    private static final String EXPECTED_EVENT_TYPE = "RecolteDeclared";

    private final SuiviRecolteQualiteService suiviRecolteQualiteService;

    public RecolteEventConsumer(SuiviRecolteQualiteService suiviRecolteQualiteService) {
        this.suiviRecolteQualiteService = suiviRecolteQualiteService;
    }

    @RabbitListener(queues = "${agrilink.rabbitmq.queue:" + RabbitMQConfig.QUEUE_RECOLTE_DECLARED + "}")
    public void consommerRecolteDeclared(RecolteEvent event) {
        log.info("[MS6 RabbitMQ] Message reçu sur {} : {}", RabbitMQConfig.QUEUE_RECOLTE_DECLARED, event);

        validerEvenement(event);

        suiviRecolteQualiteService.enregistrerSuiviDepuisEvenement(event);
    }

    private void validerEvenement(RecolteEvent event) {
        if (event == null) {
            throw rejeterDefinitivement("Payload RecolteEvent null");
        }
        if (event.getEventId() == null || event.getEventId().isBlank()) {
            throw rejeterDefinitivement("Champ obligatoire manquant : eventId");
        }
        if (!EXPECTED_EVENT_TYPE.equals(event.getEventType())) {
            throw rejeterDefinitivement("Type d'événement inattendu : " + event.getEventType());
        }
        if (event.getRecolteId() == null) {
            throw rejeterDefinitivement("Champ obligatoire manquant : recolteId (eventId=" + event.getEventId() + ")");
        }
        if (event.getProductId() == null) {
            throw rejeterDefinitivement("Champ obligatoire manquant : productId (eventId=" + event.getEventId() + ")");
        }
        if (event.getAgriculteurId() == null) {
            throw rejeterDefinitivement("Champ obligatoire manquant : agriculteurId (eventId=" + event.getEventId() + ")");
        }
        if (event.getTotalQuantity() == null || event.getTotalQuantity() <= 0) {
            throw rejeterDefinitivement("Quantité invalide dans l'événement : " + event.getTotalQuantity()
                    + " (eventId=" + event.getEventId() + ")");
        }
        if (event.getHarvestDate() == null) {
            throw rejeterDefinitivement("Champ obligatoire manquant : harvestDate (eventId=" + event.getEventId() + ")");
        }
    }

    private AmqpRejectAndDontRequeueException rejeterDefinitivement(String raison) {
        log.error("[MS6 RabbitMQ] Événement invalide envoyé vers DLQ : {}", raison);
        return new AmqpRejectAndDontRequeueException(raison);
    }
}
