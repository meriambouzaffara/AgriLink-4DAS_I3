package com.agrilink.cooperative.producer;

import com.agrilink.cooperative.dto.event.QuantiteRecolteRecueEvent;
import com.agrilink.cooperative.entity.OutboxEvent;
import com.agrilink.cooperative.entity.PropositionRecolte;
import com.agrilink.cooperative.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CooperativeEventProducer {

    private final OutboxEventRepository outboxEventRepository;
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
            outboxEventRepository.save(new OutboxEvent(event.evenementId(), message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Impossible de convertir l'evenement en JSON.", ex);
        }
    }
}
