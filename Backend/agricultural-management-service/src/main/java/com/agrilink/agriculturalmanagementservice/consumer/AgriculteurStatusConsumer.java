package com.agrilink.agriculturalmanagementservice.consumer;

import com.agrilink.agriculturalmanagementservice.dto.event.AgriculteurStatusEvent;
import com.agrilink.agriculturalmanagementservice.service.OffreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consommateur RabbitMQ traitant les changements de statut des agriculteurs emis par MS1.
 */
@Component
public class AgriculteurStatusConsumer {

    private static final Logger log = LoggerFactory.getLogger(AgriculteurStatusConsumer.class);

    private final OffreService offreService;

    public AgriculteurStatusConsumer(OffreService offreService) {
        this.offreService = offreService;
    }

    @RabbitListener(queues = "${agrilink.rabbitmq.agriculteur-status-queue:" + AgriculteurStatusRabbitConfig.QUEUE + "}")
    public void onAgriculteurStatusChanged(AgriculteurStatusEvent event) {
        if (event == null || event.agriculteurId() == null) {
            log.warn("[MS2 RabbitMQ] Evenement AgriculteurStatusEvent ignore : payload ou agriculteurId manquant.");
            return;
        }

        if (event.active()) {
            int republished = offreService.republierOffresSuspenduesParAgriculteur(event.agriculteurId());
            log.info("[MS2 RabbitMQ] Compte agriculteur reactive (eventId={}, agriculteurId={}) -> {} offre(s) republiee(s).",
                    event.eventId(), event.agriculteurId(), republished);
        } else {
            int suspended = offreService.suspendreOffresPublieesParAgriculteur(event.agriculteurId());
            log.info("[MS2 RabbitMQ] Compte agriculteur desactive (eventId={}, agriculteurId={}) -> {} offre(s) suspendue(s).",
                    event.eventId(), event.agriculteurId(), suspended);
        }
    }
}
