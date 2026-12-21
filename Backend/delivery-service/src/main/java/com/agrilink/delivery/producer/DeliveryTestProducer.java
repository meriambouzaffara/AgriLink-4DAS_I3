package com.agrilink.delivery.producer;

import com.agrilink.delivery.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Producer technique temporaire permettant de tester la publication asynchrone de messages String dans MS4.
 */
@Service
public class DeliveryTestProducer {

    private static final Logger log = LoggerFactory.getLogger(DeliveryTestProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public DeliveryTestProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendTestMessage(String message) {
        rabbitTemplate.convertAndSend(RabbitMQConfig.DELIVERY_TEST_QUEUE, message);
        log.info("Message de test envoyé vers RabbitMQ [{}] : {}", RabbitMQConfig.DELIVERY_TEST_QUEUE, message);
    }
}
