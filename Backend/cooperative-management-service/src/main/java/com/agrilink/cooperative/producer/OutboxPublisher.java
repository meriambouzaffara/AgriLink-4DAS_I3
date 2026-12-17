package com.agrilink.cooperative.producer;

import com.agrilink.cooperative.config.RabbitMQConfig;
import com.agrilink.cooperative.entity.OutboxEvent;
import com.agrilink.cooperative.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(fixedDelayString = "${agrilink.outbox.poll-interval-ms:1000}")
    @Transactional
    public void publishPendingEvents() {
        LocalDateTime now = LocalDateTime.now();
        for (OutboxEvent event : outboxEventRepository
                .findTop50ByPublishedAtIsNullAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(now)) {
            try {
                CorrelationData correlationData = new CorrelationData(event.getEventId().toString());
                rabbitTemplate.convertAndSend(
                        "",
                        RabbitMQConfig.QUEUE,
                        event.getPayload(),
                        message -> {
                            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                            message.getMessageProperties().setMessageId(event.getEventId().toString());
                            return message;
                        },
                        correlationData);
                CorrelationData.Confirm confirm = correlationData.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirm.isAck() || correlationData.getReturned() != null) {
                    throw new AmqpException("RabbitMQ n'a pas confirme le routage de l'evenement.");
                }
                event.setPublishedAt(LocalDateTime.now());
                event.setLastError(null);
                outboxEventRepository.save(event);
            } catch (AmqpException | ExecutionException | TimeoutException ex) {
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError(ex.getMessage());
                long delaySeconds = Math.min(60, 1L << Math.min(event.getAttempts(), 6));
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delaySeconds));
                outboxEventRepository.save(event);
                log.warn("Echec de publication de l'evenement outbox {} (tentative {}).",
                        event.getEventId(), event.getAttempts(), ex);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError("Publication interrompue.");
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(2));
                outboxEventRepository.save(event);
                log.warn("Publication de l'evenement outbox {} interrompue.",
                        event.getEventId(), ex);
            }
        }
    }
}
