package com.agrilink.delivery.service;

import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.mapper.DeliveryMapper;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import com.agrilink.delivery.service.impl.DeliveryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryListingServiceTest {

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private TrackingEventRepository trackingEventRepository;

    private DeliveryServiceImpl deliveryService;

    @BeforeEach
    void setUp() {
        deliveryService = new DeliveryServiceImpl(
                deliveryRepository,
                trackingEventRepository,
                new DeliveryMapper()
        );
    }

    private Delivery buildDelivery(UUID clientId, UUID transporterId, DeliveryStatus status) {
        LocalDateTime now = LocalDateTime.now();
        return Delivery.builder()
                .id(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .clientId(clientId)
                .transporterId(transporterId)
                .deliveryAddress("Adresse de test, Tunis")
                .expectedDeliveryDate(now.plusDays(2))
                .status(status)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    @Test
    void getAllDeliveries_shouldReturnMappedListAndEmptyList() {
        Delivery d1 = buildDelivery(UUID.randomUUID(), UUID.randomUUID(), DeliveryStatus.ASSIGNED);
        Delivery d2 = buildDelivery(UUID.randomUUID(), null, DeliveryStatus.PENDING);

        when(deliveryRepository.findAll()).thenReturn(List.of(d1, d2));
        List<DeliveryResponse> results = deliveryService.getAllDeliveries();

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getId()).isEqualTo(d1.getId());
        assertThat(results.get(1).getId()).isEqualTo(d2.getId());
        assertThat(results.get(1).getStatus()).isEqualTo(DeliveryStatus.PENDING);

        when(deliveryRepository.findAll()).thenReturn(List.of());
        assertThat(deliveryService.getAllDeliveries()).isEmpty();
    }

    @Test
    void getDeliveriesByClientId_shouldQueryRepositoryDirectlyAndRejectNull() {
        UUID clientId = UUID.randomUUID();
        Delivery d = buildDelivery(clientId, null, DeliveryStatus.PENDING);

        when(deliveryRepository.findByClientId(clientId)).thenReturn(List.of(d));

        List<DeliveryResponse> results = deliveryService.getDeliveriesByClientId(clientId);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).getClientId()).isEqualTo(clientId);
        verify(deliveryRepository).findByClientId(clientId);
        verify(deliveryRepository, never()).findAll();

        assertThatThrownBy(() -> deliveryService.getDeliveriesByClientId(null))
                .isInstanceOf(InvalidDeliveryOperationException.class);
    }

    @Test
    void getDeliveriesByTransporterId_shouldQueryRepositoryDirectlyAndRejectNull() {
        UUID transporterId = UUID.randomUUID();
        Delivery d = buildDelivery(UUID.randomUUID(), transporterId, DeliveryStatus.IN_TRANSIT);

        when(deliveryRepository.findByTransporterId(transporterId)).thenReturn(List.of(d));

        List<DeliveryResponse> results = deliveryService.getDeliveriesByTransporterId(transporterId);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).getTransporterId()).isEqualTo(transporterId);
        verify(deliveryRepository).findByTransporterId(transporterId);
        verify(deliveryRepository, never()).findAll();

        assertThatThrownBy(() -> deliveryService.getDeliveriesByTransporterId(null))
                .isInstanceOf(InvalidDeliveryOperationException.class);
    }
}
