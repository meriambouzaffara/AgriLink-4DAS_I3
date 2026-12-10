package com.agrilink.delivery.consumer;

import com.agrilink.delivery.config.BusinessRabbitMQConfig;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.DuplicateDeliveryException;
import com.agrilink.delivery.mapper.DeliveryMapper;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import com.agrilink.delivery.service.DeliveryService;
import com.agrilink.delivery.service.ExpectedDeliveryDateCalculator;
import com.agrilink.delivery.service.impl.DeliveryServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderConfirmedConsumerTest {

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private TrackingEventRepository trackingEventRepository;

    private DeliveryService deliveryService;
    private OrderConfirmedConsumer consumer;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = BusinessRabbitMQConfig.createBusinessObjectMapper();
        deliveryService = new DeliveryServiceImpl(
                deliveryRepository,
                trackingEventRepository,
                new DeliveryMapper()
        );
        consumer = new OrderConfirmedConsumer(
                objectMapper,
                deliveryRepository,
                deliveryService,
                new ExpectedDeliveryDateCalculator(3, "UTC")
        );
    }

    @Test
    void handleOrderConfirmed_shouldCreateDeliveryAndInitialPendingTrackingEventWithoutTypeHeaders() {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        UUID customerId = UUID.fromString("b92eaa21-f963-4934-923d-80d35f861234");
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "%s",
                  "customerId": "%s",
                  "totalAmount": 65.000,
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "confirmedAt": "2026-12-10T12:00:00Z",
                  "lines": [
                    { "productId": 101, "quantity": 10, "unitPrice": 5.000 }
                  ],
                  "syntheticDemo": false
                }
                """.formatted(orderId, customerId);

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(false);
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> {
            Delivery saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        LocalDateTime nowUtcBefore = LocalDateTime.now(ZoneOffset.UTC);
        consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json));

        ArgumentCaptor<Delivery> deliveryCaptor = ArgumentCaptor.forClass(Delivery.class);
        verify(deliveryRepository).save(deliveryCaptor.capture());

        Delivery persisted = deliveryCaptor.getValue();
        assertThat(persisted.getOrderId()).isEqualTo(orderId);
        assertThat(persisted.getClientId()).isEqualTo(customerId);
        assertThat(persisted.getDeliveryAddress()).isEqualTo("Midoun, Djerba, Tunisia");
        assertThat(persisted.getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(persisted.getExpectedDeliveryDate()).isAfter(nowUtcBefore.plusDays(2));
        assertThat(persisted.getTrackingEvents()).hasSize(1);
        assertThat(persisted.getTrackingEvents().get(0).getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(persisted.getTrackingEvents().get(0).getUpdatedBy()).isNull();
    }

    @Test
    void handleOrderConfirmed_shouldRejectInvalidUuidWithoutRequeue() {
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "not-a-uuid",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "confirmedAt": "2026-12-10T12:00:00Z",
                  "syntheticDemo": false
                }
                """;

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void handleOrderConfirmed_shouldRejectMissingOrBlankAddressWithoutRequeue() {
        String missingAddressJson = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "   ",
                  "syntheticDemo": false
                }
                """;

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(missingAddressJson)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void handleOrderConfirmed_shouldRejectAddressExceeding255CharactersWithoutRequeue() {
        String tooLongAddress = "A".repeat(256);
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "%s",
                  "syntheticDemo": false
                }
                """.formatted(tooLongAddress);

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void handleOrderConfirmed_shouldRejectSyntheticDemoEventWithoutCreatingDelivery() {
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "syntheticDemo": true
                }
                """;

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void handleOrderConfirmed_shouldIgnoreDuplicateOrderIdIdempotently() {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "%s",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "syntheticDemo": false
                }
                """.formatted(orderId);

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(true);

        consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json));

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void handleOrderConfirmed_shouldHandleConcurrentDuplicateExceptionIdempotently() {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        DeliveryService mockService = mock(DeliveryService.class);
        OrderConfirmedConsumer concurrentConsumer = new OrderConfirmedConsumer(
                objectMapper,
                deliveryRepository,
                mockService,
                new ExpectedDeliveryDateCalculator(3, "UTC")
        );
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "%s",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "syntheticDemo": false
                }
                """.formatted(orderId);

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(false, true);
        when(mockService.createDelivery(any(CreateDeliveryRequest.class)))
                .thenThrow(new DuplicateDeliveryException("Doublon"));

        concurrentConsumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json));

        verify(mockService).createDelivery(any(CreateDeliveryRequest.class));
    }

    @Test
    void handleOrderConfirmed_shouldHandleConcurrentUniqueConstraintViolationIdempotently() {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        DeliveryService mockService = mock(DeliveryService.class);
        OrderConfirmedConsumer concurrentConsumer = new OrderConfirmedConsumer(
                objectMapper,
                deliveryRepository,
                mockService,
                new ExpectedDeliveryDateCalculator(3, "UTC")
        );
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "%s",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "syntheticDemo": false
                }
                """.formatted(orderId);

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(false, true);
        when(mockService.createDelivery(any(CreateDeliveryRequest.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        concurrentConsumer.handleOrderConfirmed(jsonMessageWithoutTypeId(json));
    }

    @Test
    void handleOrderConfirmed_shouldRejectUnsupportedEventTypeAndMalformedJsonWithoutRequeue() {
        String wrongEventType = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CANCELLED",
                  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun"
                }
                """;

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId(wrongEventType)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertThatThrownBy(() -> consumer.handleOrderConfirmed(jsonMessageWithoutTypeId("{bad-json")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void handleOrderConfirmed_shouldPropagateTransientInfrastructureFailure() {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        DeliveryService mockService = mock(DeliveryService.class);
        OrderConfirmedConsumer consumerWithMock = new OrderConfirmedConsumer(
                objectMapper,
                deliveryRepository,
                mockService,
                new ExpectedDeliveryDateCalculator(3, "UTC")
        );
        String json = """
                {
                  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
                  "eventType": "ORDER_CONFIRMED",
                  "orderId": "%s",
                  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
                  "deliveryAddress": "Midoun, Djerba, Tunisia",
                  "syntheticDemo": false
                }
                """.formatted(orderId);

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(false);
        when(mockService.createDelivery(any(CreateDeliveryRequest.class)))
                .thenThrow(new QueryTimeoutException("MySQL temporairement indisponible"));

        assertThatThrownBy(() -> consumerWithMock.handleOrderConfirmed(jsonMessageWithoutTypeId(json)))
                .isInstanceOf(QueryTimeoutException.class);
    }

    private Message jsonMessageWithoutTypeId(String json) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        return new Message(json.getBytes(StandardCharsets.UTF_8), properties);
    }
}
