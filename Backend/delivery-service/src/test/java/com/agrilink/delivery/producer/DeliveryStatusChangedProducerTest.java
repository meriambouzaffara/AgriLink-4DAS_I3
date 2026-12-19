package com.agrilink.delivery.producer;

import com.agrilink.delivery.config.BusinessRabbitMQConfig;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.event.DeliveryStatusChangedDomainEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DeliveryStatusChangedProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    private ObjectMapper objectMapper;
    private DeliveryStatusChangedProducer producer;

    @BeforeEach
    void setUp() {
        objectMapper = BusinessRabbitMQConfig.createBusinessObjectMapper();
        producer = new DeliveryStatusChangedProducer(
                rabbitTemplate,
                objectMapper,
                "agrilink.ms4.delivery.exchange",
                "delivery.status.changed"
        );
    }

    @Test
    void publishDeliveryStatusChanged_shouldEmitUtcJsonWithoutTypeIdHeaders() throws Exception {
        UUID deliveryId = UUID.fromString("30f55bed-42d5-4fb5-a1e2-ba399bb71003");
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        Instant occurredAt = Instant.parse("2026-12-10T12:30:00Z");

        producer.publishDeliveryStatusChanged(
                new DeliveryStatusChangedDomainEvent(deliveryId, orderId, DeliveryStatus.ASSIGNED, occurredAt)
        );

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(
                eq("agrilink.ms4.delivery.exchange"),
                eq("delivery.status.changed"),
                messageCaptor.capture()
        );

        Message sent = messageCaptor.getValue();
        MessageProperties properties = sent.getMessageProperties();
        assertThat(properties.getContentType()).isEqualTo(MessageProperties.CONTENT_TYPE_JSON);
        assertThat(properties.getHeaders()).doesNotContainKey("__TypeId__");

        String jsonString = new String(sent.getBody(), StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(jsonString);
        assertThat(UUID.fromString(root.get("eventId").asText())).isNotNull();
        assertThat(root.get("eventType").asText()).isEqualTo("DELIVERY_STATUS_CHANGED");
        assertThat(root.get("deliveryId").asText()).isEqualTo(deliveryId.toString());
        assertThat(root.get("orderId").asText()).isEqualTo(orderId.toString());
        assertThat(root.get("status").asText()).isEqualTo("ASSIGNED");
        assertThat(root.get("occurredAt").asText()).isEqualTo("2026-12-10T12:30:00Z");
    }

    @Test
    void publishDeliveryStatusChanged_shouldGenerateUniqueEventIdPerEvent() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        producer.publishDeliveryStatusChanged(
                new DeliveryStatusChangedDomainEvent(deliveryId, orderId, DeliveryStatus.PENDING, Instant.now())
        );
        producer.publishDeliveryStatusChanged(
                new DeliveryStatusChangedDomainEvent(deliveryId, orderId, DeliveryStatus.ASSIGNED, Instant.now())
        );

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate, times(2)).send(
                eq("agrilink.ms4.delivery.exchange"),
                eq("delivery.status.changed"),
                messageCaptor.capture()
        );

        String eventId1 = objectMapper.readTree(messageCaptor.getAllValues().get(0).getBody()).get("eventId").asText();
        String eventId2 = objectMapper.readTree(messageCaptor.getAllValues().get(1).getBody()).get("eventId").asText();
        assertThat(eventId1).isNotEqualTo(eventId2);
    }

    @Test
    void publishDeliveryStatusChanged_shouldLogAndNotThrowWhenBrokerFails() {
        doThrow(new AmqpConnectException(new RuntimeException("Broker down")))
                .when(rabbitTemplate).send(eq("agrilink.ms4.delivery.exchange"), eq("delivery.status.changed"), any(Message.class));

        producer.publishDeliveryStatusChanged(
                new DeliveryStatusChangedDomainEvent(UUID.randomUUID(), UUID.randomUUID(), DeliveryStatus.PENDING, Instant.now())
        );
    }
}
