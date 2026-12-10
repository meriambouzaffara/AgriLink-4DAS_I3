package com.agrilink.agriculturalmanagementservice.consumer;

import com.agrilink.agriculturalmanagementservice.dto.event.QuantiteRecolteRecueEvent;
import com.agrilink.agriculturalmanagementservice.service.RecolteService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class QuantiteRecolteRecueConsumer {

    private final ObjectMapper objectMapper;
    private final RecolteService recolteService;

    @RabbitListener(queues = QuantiteRecolteRecueRabbitConfig.QUEUE)
    public void recevoir(String message) {
        try {
            QuantiteRecolteRecueEvent event = objectMapper.readValue(message, QuantiteRecolteRecueEvent.class);
            recolteService.enregistrerQuantiteRecue(event);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Message QuantiteRecolteRecue invalide.", ex);
        }
    }
}
