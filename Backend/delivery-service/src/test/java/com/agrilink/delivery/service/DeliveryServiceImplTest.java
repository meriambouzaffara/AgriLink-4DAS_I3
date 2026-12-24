package com.agrilink.delivery.service;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryInfoRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.entity.TrackingEvent;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.DeliveryNotFoundException;
import com.agrilink.delivery.exception.DuplicateDeliveryException;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.InvalidDeliveryStatusException;
import com.agrilink.delivery.exception.InvalidDeliveryUpdateException;
import com.agrilink.delivery.exception.TransporterNotFoundException;
import com.agrilink.delivery.mapper.DeliveryMapper;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import com.agrilink.delivery.service.impl.DeliveryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceImplTest {

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private TrackingEventRepository trackingEventRepository;

    private DeliveryServiceImpl deliveryService;

    private UUID deliveryId;
    private UUID orderId;
    private UUID clientId;
    private UUID transporterId;
    private LocalDateTime expectedDate;

    @BeforeEach
    void setUp() {
        deliveryService = new DeliveryServiceImpl(
                deliveryRepository,
                trackingEventRepository,
                new DeliveryMapper()
        );
        deliveryId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        clientId = UUID.randomUUID();
        transporterId = UUID.randomUUID();
        expectedDate = LocalDateTime.now().plusDays(2);
    }

    @Test
    void createDelivery_shouldCreatePendingDeliveryWithInitialTrackingEvent() {
        CreateDeliveryRequest request = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("12 Avenue Habib Bourguiba, Tunis")
                .expectedDeliveryDate(expectedDate)
                .build();

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(false);
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> {
            Delivery saved = invocation.getArgument(0);
            saved.setId(deliveryId);
            return saved;
        });

        DeliveryResponse response = deliveryService.createDelivery(request);

        assertThat(response.getId()).isEqualTo(deliveryId);
        assertThat(response.getOrderId()).isEqualTo(orderId);
        assertThat(response.getClientId()).isEqualTo(clientId);
        assertThat(response.getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(response.getTransporterId()).isNull();

        ArgumentCaptor<Delivery> captor = ArgumentCaptor.forClass(Delivery.class);
        verify(deliveryRepository).save(captor.capture());
        Delivery persisted = captor.getValue();
        assertThat(persisted.getTrackingEvents()).hasSize(1);
        assertThat(persisted.getTrackingEvents().get(0).getStatus()).isEqualTo(DeliveryStatus.PENDING);
    }

    @Test
    void createDelivery_shouldThrowDuplicateDeliveryExceptionWhenOrderIdExists() {
        CreateDeliveryRequest request = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Rue de la Liberté, Sfax")
                .expectedDeliveryDate(expectedDate)
                .build();

        when(deliveryRepository.existsByOrderId(orderId)).thenReturn(true);

        assertThatThrownBy(() -> deliveryService.createDelivery(request))
                .isInstanceOf(DuplicateDeliveryException.class)
                .hasMessageContaining(orderId.toString());

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void assignTransporter_shouldAssignWhenPendingAndAddTrackingEvent() {
        Delivery delivery = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(delivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DeliveryResponse response = deliveryService.assignTransporter(
                deliveryId,
                AssignTransporterRequest.builder().transporterId(transporterId).build()
        );

        assertThat(response.getTransporterId()).isEqualTo(transporterId);
        assertThat(response.getStatus()).isEqualTo(DeliveryStatus.ASSIGNED);
        assertThat(delivery.getTrackingEvents()).hasSize(1);
        assertThat(delivery.getTrackingEvents().get(0).getStatus()).isEqualTo(DeliveryStatus.ASSIGNED);
        assertThat(delivery.getTrackingEvents().get(0).getUpdatedBy()).isEqualTo(transporterId);
    }

    @Test
    void assignTransporter_shouldRejectReassignmentWhenAlreadyAssigned() {
        Delivery delivery = buildDelivery(DeliveryStatus.ASSIGNED, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(delivery));

        assertThatThrownBy(() -> deliveryService.assignTransporter(
                deliveryId,
                AssignTransporterRequest.builder().transporterId(UUID.randomUUID()).build()
        ))
                .isInstanceOf(InvalidDeliveryOperationException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void updateDeliveryStatus_shouldAllowFullNominalLifecycleAndSetDeliveredAt() {
        UUID adminActor = UUID.randomUUID();
        Delivery delivery = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(delivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // PENDING -> ASSIGNED must go through assignTransporter, not updateDeliveryStatus
        deliveryService.assignTransporter(
                deliveryId,
                AssignTransporterRequest.builder().transporterId(transporterId).build(),
                adminActor
        );
        deliveryService.updateDeliveryStatus(deliveryId, statusRequest(DeliveryStatus.PICKED_UP, null), transporterId);
        deliveryService.updateDeliveryStatus(deliveryId, statusRequest(DeliveryStatus.IN_TRANSIT, null), transporterId);
        DeliveryResponse delivered = deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.DELIVERED, null),
                adminActor
        );

        assertThat(delivered.getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(delivered.getDeliveredAt()).isNotNull();
        assertThat(delivery.getTrackingEvents()).hasSize(4);
        assertThat(delivery.getTrackingEvents().get(0).getUpdatedBy()).isEqualTo(adminActor);
        assertThat(delivery.getTrackingEvents().get(1).getUpdatedBy()).isEqualTo(transporterId);
        assertThat(delivery.getTrackingEvents().get(2).getUpdatedBy()).isEqualTo(transporterId);
        assertThat(delivery.getTrackingEvents().get(3).getUpdatedBy()).isEqualTo(adminActor);
    }

    @Test
    void updateDeliveryStatus_shouldRejectPendingToAssignedTransition() {
        Delivery pending = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.ASSIGNED, null),
                UUID.randomUUID()
        ))
                .isInstanceOf(InvalidDeliveryStatusException.class)
                .hasMessageContaining("PENDING -> ASSIGNED");

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void updateDeliveryStatus_shouldAllowCancellationFromPendingAndAssigned() {
        Delivery pendingDelivery = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pendingDelivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DeliveryResponse cancelledPending = deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.CANCELLED, null)
        );
        assertThat(cancelledPending.getStatus()).isEqualTo(DeliveryStatus.CANCELLED);

        Delivery assignedDelivery = buildDelivery(DeliveryStatus.ASSIGNED, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(assignedDelivery));

        DeliveryResponse cancelledAssigned = deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.CANCELLED, null)
        );
        assertThat(cancelledAssigned.getStatus()).isEqualTo(DeliveryStatus.CANCELLED);
    }

    @Test
    void updateDeliveryStatus_shouldAllowFailedFromPickedUpAndInTransitWithReason() {
        Delivery pickedUp = buildDelivery(DeliveryStatus.PICKED_UP, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pickedUp));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DeliveryResponse failedPickedUp = deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.FAILED, "Colis endommagé avant départ")
        );
        assertThat(failedPickedUp.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(failedPickedUp.getFailureReason()).isEqualTo("Colis endommagé avant départ");

        Delivery inTransit = buildDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(inTransit));

        DeliveryResponse failedInTransit = deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.FAILED, "Client absent à l'adresse")
        );
        assertThat(failedInTransit.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(failedInTransit.getFailureReason()).isEqualTo("Client absent à l'adresse");
    }

    @Test
    void updateDeliveryStatus_shouldRequireFailureReasonWhenFailed() {
        Delivery inTransit = buildDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(inTransit));

        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                deliveryId,
                statusRequest(DeliveryStatus.FAILED, "   ")
        ))
                .isInstanceOf(InvalidDeliveryStatusException.class)
                .hasMessageContaining("failureReason");

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void updateDeliveryStatus_shouldRejectForbiddenTransitionsAndTerminalStates() {
        Delivery pending = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                deliveryId, statusRequest(DeliveryStatus.DELIVERED, null)
        )).isInstanceOf(InvalidDeliveryStatusException.class);

        Delivery pickedUp = buildDelivery(DeliveryStatus.PICKED_UP, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pickedUp));
        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                deliveryId, statusRequest(DeliveryStatus.CANCELLED, null)
        )).isInstanceOf(InvalidDeliveryStatusException.class);

        Delivery delivered = buildDelivery(DeliveryStatus.DELIVERED, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(delivered));
        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                deliveryId, statusRequest(DeliveryStatus.FAILED, "Erreur tardive")
        )).isInstanceOf(InvalidDeliveryStatusException.class);
    }

    @Test
    void getDeliveryByIdAndOrderId_shouldReturnDeliveryOrThrowNotFound() {
        Delivery delivery = buildDelivery(DeliveryStatus.PENDING, null);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(delivery));
        when(deliveryRepository.findByOrderId(orderId)).thenReturn(Optional.of(delivery));

        assertThat(deliveryService.getDeliveryById(deliveryId).getOrderId()).isEqualTo(orderId);
        assertThat(deliveryService.getDeliveryByOrderId(orderId).getId()).isEqualTo(deliveryId);

        UUID unknownId = UUID.randomUUID();
        when(deliveryRepository.findById(unknownId)).thenReturn(Optional.empty());
        when(deliveryRepository.findByOrderId(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> deliveryService.getDeliveryById(unknownId))
                .isInstanceOf(DeliveryNotFoundException.class);
        assertThatThrownBy(() -> deliveryService.getDeliveryByOrderId(unknownId))
                .isInstanceOf(DeliveryNotFoundException.class);
    }

    @Test
    void getDeliveryTracking_shouldReturnOrderedEventsOrThrowNotFound() {
        LocalDateTime t1 = LocalDateTime.now().minusHours(2);
        LocalDateTime t2 = LocalDateTime.now().minusHours(1);
        TrackingEvent e1 = TrackingEvent.builder()
                .id(UUID.randomUUID())
                .status(DeliveryStatus.PENDING)
                .eventDate(t1)
                .description("Créée")
                .build();
        TrackingEvent e2 = TrackingEvent.builder()
                .id(UUID.randomUUID())
                .status(DeliveryStatus.ASSIGNED)
                .eventDate(t2)
                .description("Affectée")
                .updatedBy(transporterId)
                .build();

        when(deliveryRepository.existsById(deliveryId)).thenReturn(true);
        when(trackingEventRepository.findByDelivery_IdOrderByEventDateAsc(deliveryId))
                .thenReturn(List.of(e1, e2));

        List<TrackingEventResponse> tracking = deliveryService.getDeliveryTracking(deliveryId);
        assertThat(tracking).hasSize(2);
        assertThat(tracking.get(0).getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(tracking.get(1).getStatus()).isEqualTo(DeliveryStatus.ASSIGNED);

        UUID unknownId = UUID.randomUUID();
        when(deliveryRepository.existsById(unknownId)).thenReturn(false);
        assertThatThrownBy(() -> deliveryService.getDeliveryTracking(unknownId))
                .isInstanceOf(DeliveryNotFoundException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void countActiveDeliveriesByTransporter_shouldIncludeOnlyActiveStatusesAndExcludeTerminalOnes() {
        when(deliveryRepository.countByTransporterIdAndStatusIn(eq(transporterId), any(Collection.class)))
                .thenReturn(3L);

        long count = deliveryService.countActiveDeliveriesByTransporter(transporterId);

        assertThat(count).isEqualTo(3L);
        ArgumentCaptor<Collection<DeliveryStatus>> statusesCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(deliveryRepository).countByTransporterIdAndStatusIn(eq(transporterId), statusesCaptor.capture());
        assertThat(statusesCaptor.getValue())
                .containsExactlyInAnyOrder(
                        DeliveryStatus.ASSIGNED,
                        DeliveryStatus.PICKED_UP,
                        DeliveryStatus.IN_TRANSIT
                )
                .doesNotContain(
                        DeliveryStatus.PENDING,
                        DeliveryStatus.DELIVERED,
                        DeliveryStatus.FAILED,
                        DeliveryStatus.CANCELLED
                );
    }

    @Test
    @SuppressWarnings("unchecked")
    void countActiveDeliveriesByTransporter_shouldReturnZeroWhenNoActiveDeliveries() {
        when(deliveryRepository.countByTransporterIdAndStatusIn(eq(transporterId), any(Collection.class)))
                .thenReturn(0L);

        long count = deliveryService.countActiveDeliveriesByTransporter(transporterId);

        assertThat(count).isZero();
    }

    @Test
    void countActiveDeliveriesByTransporter_shouldThrowWhenTransporterIdIsNull() {
        assertThatThrownBy(() -> deliveryService.countActiveDeliveriesByTransporter(null))
                .isInstanceOf(InvalidDeliveryOperationException.class)
                .hasMessageContaining("transporteur");

        verify(deliveryRepository, never()).countByTransporterIdAndStatusIn(any(), any());
    }

    @Test
    void assignTransporter_shouldInvokeValidatorAndRejectWhenInvalid() {
        TransporterValidator validator = mock(TransporterValidator.class);
        DeliveryServiceImpl validatedService = new DeliveryServiceImpl(
                deliveryRepository,
                trackingEventRepository,
                new DeliveryMapper(),
                null,
                validator
        );
        Delivery pending = buildDelivery(DeliveryStatus.PENDING, null);
        UUID adminId = UUID.randomUUID();
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pending));
        doThrow(new TransporterNotFoundException("Introuvable"))
                .when(validator).validateTransporter(transporterId);

        assertThatThrownBy(() -> validatedService.assignTransporter(
                deliveryId,
                AssignTransporterRequest.builder().transporterId(transporterId).build(),
                adminId
        )).isInstanceOf(TransporterNotFoundException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void updateDeliveryInfo_shouldUpdateAllowedFieldsInPendingAndAssignedAndPreserveOthers() {
        UUID adminId = UUID.randomUUID();
        Delivery pending = buildDelivery(DeliveryStatus.PENDING, null);
        LocalDateTime originalDate = pending.getExpectedDeliveryDate();
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pending));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> inv.getArgument(0));

        DeliveryResponse updatedAddress = deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().deliveryAddress("  Nouvelle Adresse, Sfax  ").build(),
                adminId
        );
        assertThat(updatedAddress.getDeliveryAddress()).isEqualTo("Nouvelle Adresse, Sfax");
        assertThat(updatedAddress.getExpectedDeliveryDate()).isEqualTo(originalDate);
        assertThat(pending.getTrackingEvents()).hasSize(1);
        assertThat(pending.getTrackingEvents().get(0).getUpdatedBy()).isEqualTo(adminId);

        Delivery assigned = buildDelivery(DeliveryStatus.ASSIGNED, transporterId);
        String originalAddress = assigned.getDeliveryAddress();
        LocalDateTime newDate = LocalDateTime.now().plusDays(5);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(assigned));

        DeliveryResponse updatedDate = deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().expectedDeliveryDate(newDate).build(),
                adminId
        );
        assertThat(updatedDate.getDeliveryAddress()).isEqualTo(originalAddress);
        assertThat(updatedDate.getExpectedDeliveryDate()).isEqualTo(newDate);
    }

    @Test
    void updateDeliveryInfo_shouldRejectInvalidPayloadAndNonEditableStatuses() {
        Delivery pending = buildDelivery(DeliveryStatus.PENDING, null);
        assertThatThrownBy(() -> deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().build(),
                UUID.randomUUID()
        )).isInstanceOf(InvalidDeliveryUpdateException.class);

        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().deliveryAddress("   ").build(),
                UUID.randomUUID()
        )).isInstanceOf(InvalidDeliveryUpdateException.class);

        assertThatThrownBy(() -> deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().expectedDeliveryDate(LocalDateTime.now().minusDays(1)).build(),
                UUID.randomUUID()
        )).isInstanceOf(InvalidDeliveryUpdateException.class);

        Delivery pickedUp = buildDelivery(DeliveryStatus.PICKED_UP, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(pickedUp));
        assertThatThrownBy(() -> deliveryService.updateDeliveryInfo(
                deliveryId,
                UpdateDeliveryInfoRequest.builder().deliveryAddress("Autre adresse").build(),
                UUID.randomUUID()
        )).isInstanceOf(InvalidDeliveryOperationException.class);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void confirmReception_shouldTransitionInTransitToDeliveredWithClientActorAndEvent() {
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        DeliveryServiceImpl serviceWithEvents = new DeliveryServiceImpl(
                deliveryRepository,
                trackingEventRepository,
                new DeliveryMapper(),
                publisher
        );
        Delivery inTransit = buildDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(inTransit));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> inv.getArgument(0));

        DeliveryResponse delivered = serviceWithEvents.confirmReception(deliveryId, clientId);
        assertThat(delivered.getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(delivered.getDeliveredAt()).isNotNull();
        assertThat(inTransit.getTrackingEvents()).hasSize(1);
        assertThat(inTransit.getTrackingEvents().get(0).getUpdatedBy()).isEqualTo(clientId);
        assertThat(inTransit.getTrackingEvents().get(0).getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        verify(publisher).publishEvent(any(Object.class));

        // Reject non-owner
        assertThatThrownBy(() -> serviceWithEvents.confirmReception(deliveryId, UUID.randomUUID()))
                .isInstanceOf(InvalidDeliveryOperationException.class);

        // Reject non-IN_TRANSIT status
        Delivery assigned = buildDelivery(DeliveryStatus.ASSIGNED, transporterId);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(assigned));
        assertThatThrownBy(() -> serviceWithEvents.confirmReception(deliveryId, clientId))
                .isInstanceOf(InvalidDeliveryStatusException.class);
    }

    private Delivery buildDelivery(DeliveryStatus status, UUID assignedTransporter) {
        return Delivery.builder()
                .id(deliveryId)
                .orderId(orderId)
                .clientId(clientId)
                .transporterId(assignedTransporter)
                .deliveryAddress("Adresse de test, Sousse")
                .expectedDeliveryDate(expectedDate)
                .status(status)
                .createdAt(LocalDateTime.now().minusHours(3))
                .updatedAt(LocalDateTime.now().minusHours(3))
                .trackingEvents(new ArrayList<>())
                .build();
    }

    private UpdateDeliveryStatusRequest statusRequest(DeliveryStatus status, String failureReason) {
        return UpdateDeliveryStatusRequest.builder()
                .status(status)
                .failureReason(failureReason)
                .build();
    }
}
