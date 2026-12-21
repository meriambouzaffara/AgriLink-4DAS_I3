package com.agrilink.agriculturalmanagementservice.producer;

import com.agrilink.agriculturalmanagementservice.config.RabbitMQConfig;
import com.agrilink.agriculturalmanagementservice.entity.OutboxEvent;
import com.agrilink.agriculturalmanagementservice.entity.OutboxEvent.OutboxStatus;
import com.agrilink.agriculturalmanagementservice.entity.Recolte;
import com.agrilink.agriculturalmanagementservice.event.RecolteEvent;
import com.agrilink.agriculturalmanagementservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class RecolteOutboxService {

    private static final Logger log = LoggerFactory.getLogger(RecolteOutboxService.class);
    public static final String EVENT_TYPE_RECOLTE_DECLARED = "RecolteDeclared";

    private final OutboxEventRepository outboxEventRepository;
    private final RecolteEventProducer recolteEventProducer;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate requiresNewTransactionTemplate;

    @Value("${agrilink.rabbitmq.exchange:" + RabbitMQConfig.EXCHANGE_NAME + "}")
    private String exchangeName = RabbitMQConfig.EXCHANGE_NAME;

    @Value("${agrilink.rabbitmq.routing-key:" + RabbitMQConfig.ROUTING_KEY_RECOLTE_DECLARED + "}")
    private String routingKey = RabbitMQConfig.ROUTING_KEY_RECOLTE_DECLARED;

    @Value("${agrilink.outbox.max-retries:100}")
    private int maxRetries = 100;

    public RecolteOutboxService(OutboxEventRepository outboxEventRepository,
                                RecolteEventProducer recolteEventProducer,
                                ApplicationEventPublisher applicationEventPublisher,
                                JsonMapper jsonMapper,
                                PlatformTransactionManager transactionManager) {
        this.outboxEventRepository = outboxEventRepository;
        this.recolteEventProducer = recolteEventProducer;
        this.applicationEventPublisher = applicationEventPublisher;
        this.jsonMapper = jsonMapper;
        this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public OutboxEvent enregistrerEvenementRecolteDeclared(Recolte recolte) {
        RecolteEvent event = RecolteEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .eventType(EVENT_TYPE_RECOLTE_DECLARED)
                .recolteId(recolte.getId())
                .productId(recolte.getProduit().getId())
                .agriculteurId(recolte.getAgriculteurId())
                .totalQuantity(recolte.getQuantiteTotale())
                .harvestDate(recolte.getDateRecolte())
                .build();

        String payload = jsonMapper.writeValueAsString(event);

        OutboxEvent outboxEvent = new OutboxEvent();
        outboxEvent.setEventId(event.getEventId());
        outboxEvent.setEventType(event.getEventType());
        outboxEvent.setAggregateId(recolte.getId());
        outboxEvent.setExchangeName(exchangeName);
        outboxEvent.setRoutingKey(routingKey);
        outboxEvent.setPayload(payload);
        outboxEvent.setStatus(OutboxStatus.PENDING);
        outboxEvent.setRetryCount(0);
        outboxEvent.setNextAttemptAt(LocalDateTime.now());

        OutboxEvent saved = outboxEventRepository.save(outboxEvent);
        log.debug("[MS2 Outbox] Événement enregistré en Outbox (outboxId={}, eventId={}, recolteId={})",
                saved.getId(), saved.getEventId(), saved.getAggregateId());

        applicationEventPublisher.publishEvent(new OutboxEventCreatedEvent(saved.getId()));
        return saved;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOutboxEventCreated(OutboxEventCreatedEvent event) {
        tenterPublication(event.outboxId());
    }

    @Scheduled(fixedDelayString = "${agrilink.outbox.poll-interval-ms:5000}")
    public void relayerEvenementsEnAttente() {
        List<OutboxEvent> pendingEvents = outboxEventRepository
                .findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        OutboxStatus.PENDING,
                        LocalDateTime.now()
                );

        if (pendingEvents.isEmpty()) {
            return;
        }

        log.debug("[MS2 Outbox] {} événement(s) en attente à relayer vers RabbitMQ", pendingEvents.size());
        for (OutboxEvent outboxEvent : pendingEvents) {
            tenterPublication(outboxEvent.getId());
        }
    }

    public synchronized void tenterPublication(UUID outboxId) {
        OutboxEvent outbox = requiresNewTransactionTemplate.execute(status ->
                outboxEventRepository.findById(outboxId).orElse(null)
        );
        if (outbox == null || outbox.getStatus() != OutboxStatus.PENDING) {
            return;
        }

        try {
            RecolteEvent recolteEvent = jsonMapper.readValue(outbox.getPayload(), RecolteEvent.class);
            recolteEventProducer.publierRecolteDeclared(recolteEvent);

            requiresNewTransactionTemplate.executeWithoutResult(status ->
                    outboxEventRepository.findById(outboxId).ifPresent(entity -> {
                        entity.setStatus(OutboxStatus.SENT);
                        entity.setPublishedAt(LocalDateTime.now());
                        entity.setLastError(null);
                        outboxEventRepository.save(entity);
                    })
            );
        } catch (Exception ex) {
            requiresNewTransactionTemplate.executeWithoutResult(status ->
                    outboxEventRepository.findById(outboxId).ifPresent(entity -> {
                        int nextRetryCount = entity.getRetryCount() + 1;
                        entity.setRetryCount(nextRetryCount);
                        entity.setLastError(tronquerErreur(ex.getMessage()));

                        if (nextRetryCount >= maxRetries) {
                            entity.setStatus(OutboxStatus.FAILED);
                            log.error("[MS2 Outbox] Échec définitif de publication après {} tentatives (eventId={}, recolteId={}) : {}",
                                    nextRetryCount, entity.getEventId(), entity.getAggregateId(), ex.getMessage());
                        } else {
                            long delaySeconds = Math.min(30L, Math.max(2L, nextRetryCount * 2L));
                            entity.setNextAttemptAt(LocalDateTime.now().plusSeconds(delaySeconds));
                            log.warn("[MS2 Outbox] RabbitMQ indisponible ou publication échouée (tentative {}/{} pour eventId={}). Nouvelle tentative dans {}s : {}",
                                    nextRetryCount, maxRetries, entity.getEventId(), delaySeconds, ex.getMessage());
                        }

                        outboxEventRepository.save(entity);
                    })
            );
        }
    }

    private String tronquerErreur(String message) {
        if (message == null) {
            return "Erreur inconnue";
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    public record OutboxEventCreatedEvent(UUID outboxId) {
    }
}
