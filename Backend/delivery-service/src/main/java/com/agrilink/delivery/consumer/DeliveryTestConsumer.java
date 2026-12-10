package com.agrilink.delivery.consumer;

import com.agrilink.delivery.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Consumer technique temporaire écoutant la queue de test MS4.
 */
@Service
public class DeliveryTestConsumer {

    private static final Logger log = LoggerFactory.getLogger(DeliveryTestConsumer.class);

    private final AtomicReference<String> lastReceivedMessage = new AtomicReference<>();

    @RabbitListener(queues = RabbitMQConfig.DELIVERY_TEST_QUEUE)
    public void receiveTestMessage(String message) {
        lastReceivedMessage.set(message);
        log.info("Message de test reçu depuis RabbitMQ [{}] : {}", RabbitMQConfig.DELIVERY_TEST_QUEUE, message);
    }

    public String getLastReceivedMessage() {
        return lastReceivedMessage.get();
    }
}
