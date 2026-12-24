package com.agrilink.delivery.repository;

import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.entity.TrackingEvent;
import com.agrilink.delivery.enums.DeliveryStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:delivery_test_db;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "eureka.client.enabled=false"
})
class DeliveryRepositoryJpaTest {

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private TrackingEventRepository trackingEventRepository;

    private Delivery newDelivery(UUID orderId, UUID clientId, UUID transporterId, DeliveryStatus status) {
        LocalDateTime now = LocalDateTime.now();
        return Delivery.builder()
                .orderId(orderId)
                .clientId(clientId)
                .transporterId(transporterId)
                .deliveryAddress("15 Avenue Habib Bourguiba, Tunis")
                .expectedDeliveryDate(now.plusDays(2))
                .status(status)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    @Test
    void orderId_shouldEnforceUniqueConstraint() {
        UUID orderId = UUID.randomUUID();
        deliveryRepository.saveAndFlush(newDelivery(orderId, UUID.randomUUID(), null, DeliveryStatus.PENDING));

        assertThatThrownBy(() ->
                deliveryRepository.saveAndFlush(newDelivery(orderId, UUID.randomUUID(), null, DeliveryStatus.PENDING))
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findByClientIdAndTransporterIdAndActiveCount_shouldQueryAccurately() {
        UUID clientA = UUID.randomUUID();
        UUID clientB = UUID.randomUUID();
        UUID transporterA = UUID.randomUUID();
        UUID transporterB = UUID.randomUUID();

        deliveryRepository.saveAndFlush(newDelivery(UUID.randomUUID(), clientA, transporterA, DeliveryStatus.ASSIGNED));
        deliveryRepository.saveAndFlush(newDelivery(UUID.randomUUID(), clientA, transporterA, DeliveryStatus.IN_TRANSIT));
        deliveryRepository.saveAndFlush(newDelivery(UUID.randomUUID(), clientA, transporterA, DeliveryStatus.DELIVERED));
        deliveryRepository.saveAndFlush(newDelivery(UUID.randomUUID(), clientB, transporterB, DeliveryStatus.PICKED_UP));
        deliveryRepository.saveAndFlush(newDelivery(UUID.randomUUID(), clientB, null, DeliveryStatus.PENDING));

        assertThat(deliveryRepository.findByClientId(clientA)).hasSize(3);
        assertThat(deliveryRepository.findByClientId(clientB)).hasSize(2);
        assertThat(deliveryRepository.findByTransporterId(transporterA)).hasSize(3);
        assertThat(deliveryRepository.findByTransporterId(transporterB)).hasSize(1);

        Set<DeliveryStatus> activeStatuses = Set.of(
                DeliveryStatus.ASSIGNED,
                DeliveryStatus.PICKED_UP,
                DeliveryStatus.IN_TRANSIT
        );
        assertThat(deliveryRepository.countByTransporterIdAndStatusIn(transporterA, activeStatuses)).isEqualTo(2L);
        assertThat(deliveryRepository.countByTransporterIdAndStatusIn(transporterB, activeStatuses)).isEqualTo(1L);
        assertThat(deliveryRepository.countByTransporterIdAndStatusIn(UUID.randomUUID(), activeStatuses)).isZero();
    }

    @Test
    void trackingEvents_shouldPersistWithCascadeAndReturnInChronologicalOrder() {
        Delivery delivery = newDelivery(UUID.randomUUID(), UUID.randomUUID(), null, DeliveryStatus.PENDING);
        LocalDateTime t1 = LocalDateTime.of(2026, 12, 20, 10, 0);
        LocalDateTime t2 = LocalDateTime.of(2026, 12, 20, 11, 30);
        LocalDateTime t3 = LocalDateTime.of(2026, 12, 20, 12, 15);

        // Added intentionally out of order
        delivery.addTrackingEvent(TrackingEvent.builder()
                .status(DeliveryStatus.PICKED_UP)
                .eventDate(t3)
                .description("Récupérée")
                .build());
        delivery.addTrackingEvent(TrackingEvent.builder()
                .status(DeliveryStatus.PENDING)
                .eventDate(t1)
                .description("Créée")
                .build());
        delivery.addTrackingEvent(TrackingEvent.builder()
                .status(DeliveryStatus.ASSIGNED)
                .eventDate(t2)
                .description("Affectée")
                .build());

        Delivery saved = deliveryRepository.saveAndFlush(delivery);
        saved.setDeliveryAddress("Nouvelle adresse, Sfax");
        deliveryRepository.saveAndFlush(saved);

        List<TrackingEvent> events = trackingEventRepository.findByDelivery_IdOrderByEventDateAsc(saved.getId());
        assertThat(events).hasSize(3);
        assertThat(events)
                .extracting(TrackingEvent::getStatus)
                .containsExactly(DeliveryStatus.PENDING, DeliveryStatus.ASSIGNED, DeliveryStatus.PICKED_UP);
        assertThat(deliveryRepository.findById(saved.getId()).orElseThrow().getDeliveryAddress())
                .isEqualTo("Nouvelle adresse, Sfax");
    }
}
