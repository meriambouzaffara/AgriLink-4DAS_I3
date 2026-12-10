package com.agrilink.cooperative.producer;

import com.agrilink.cooperative.config.RabbitMQConfig;
import com.agrilink.cooperative.dto.event.QuantiteRecolteRecueEvent;
import com.agrilink.cooperative.entity.PropositionRecolte;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CooperativeEventProducer {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publierQuantiteRecolteRecue(PropositionRecolte proposition) {
        publierQuantiteRecolteRecue(
                proposition.getRecolteId(),
                proposition.getQuantiteRecue());
    }

    public void publierQuantiteRecolteRecue(UUID recolteId, BigDecimal quantiteRecue) {
        QuantiteRecolteRecueEvent event = new QuantiteRecolteRecueEvent(
                UUID.randomUUID(),
                recolteId,
                quantiteRecue
        );

        try {
            String message = objectMapper.writeValueAsString(event);
            rabbitTemplate.convertAndSend(RabbitMQConfig.QUEUE, message);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Impossible de convertir l'evenement en JSON.", ex);
        }
    }
}
