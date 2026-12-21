package com.agrilink.delivery.producer;

import com.agrilink.delivery.config.RabbitMQConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DeliveryTestProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private DeliveryTestProducer deliveryTestProducer;

    @Test
    void sendTestMessage_shouldPublishStringToDedicatedTestQueue() {
        String payload = "MS4 RabbitMQ test message";

        deliveryTestProducer.sendTestMessage(payload);

        verify(rabbitTemplate).convertAndSend(RabbitMQConfig.DELIVERY_TEST_QUEUE, payload);
    }
}
