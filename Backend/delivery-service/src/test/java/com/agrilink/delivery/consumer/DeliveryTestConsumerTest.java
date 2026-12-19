package com.agrilink.delivery.consumer;

import com.agrilink.delivery.config.RabbitMQConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryTestConsumerTest {

    @Test
    void receiveTestMessage_shouldListenToTestQueueAndStoreReceivedString() throws NoSuchMethodException {
        Method method = DeliveryTestConsumer.class.getMethod("receiveTestMessage", String.class);
        RabbitListener listener = method.getAnnotation(RabbitListener.class);

        assertThat(listener).isNotNull();
        assertThat(listener.queues()).containsExactly(RabbitMQConfig.DELIVERY_TEST_QUEUE);

        DeliveryTestConsumer consumer = new DeliveryTestConsumer();
        String payload = "MS4 RabbitMQ test message";

        consumer.receiveTestMessage(payload);

        assertThat(consumer.getLastReceivedMessage()).isEqualTo(payload);
    }
}
