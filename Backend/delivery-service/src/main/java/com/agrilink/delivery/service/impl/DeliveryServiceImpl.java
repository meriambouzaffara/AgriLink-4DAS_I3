package com.agrilink.delivery.service.impl;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryInfoRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.entity.TrackingEvent;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.event.DeliveryStatusChangedDomainEvent;
import com.agrilink.delivery.exception.DeliveryNotFoundException;
import com.agrilink.delivery.exception.DuplicateDeliveryException;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.InvalidDeliveryStatusException;
import com.agrilink.delivery.exception.InvalidDeliveryUpdateException;
import com.agrilink.delivery.mapper.DeliveryMapper;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import com.agrilink.delivery.service.DeliveryService;
import com.agrilink.delivery.service.TransporterValidator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Implémentation de la logique métier du microservice MS4 - Delivery Management.
 */
@Service
@Transactional
public class DeliveryServiceImpl implements DeliveryService {

    private static final Map<DeliveryStatus, Set<DeliveryStatus>> ALLOWED_TRANSITIONS = createAllowedTransitions();
    private static final Set<DeliveryStatus> TERMINAL_STATUSES = EnumSet.of(
            DeliveryStatus.DELIVERED,
            DeliveryStatus.FAILED,
            DeliveryStatus.CANCELLED
    );
    private static final Set<DeliveryStatus> ACTIVE_DELIVERY_STATUSES = EnumSet.of(
            DeliveryStatus.ASSIGNED,
            DeliveryStatus.PICKED_UP,
            DeliveryStatus.IN_TRANSIT
    );
    private static final Set<DeliveryStatus> EDITABLE_DELIVERY_STATUSES = EnumSet.of(
            DeliveryStatus.PENDING,
            DeliveryStatus.ASSIGNED
    );

    private final DeliveryRepository deliveryRepository;
    private final TrackingEventRepository trackingEventRepository;
    private final DeliveryMapper deliveryMapper;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final TransporterValidator transporterValidator;

    public DeliveryServiceImpl(
            DeliveryRepository deliveryRepository,
            TrackingEventRepository trackingEventRepository,
            DeliveryMapper deliveryMapper) {
        this(deliveryRepository, trackingEventRepository, deliveryMapper, null, (TransporterValidator) null);
    }

    public DeliveryServiceImpl(
            DeliveryRepository deliveryRepository,
            TrackingEventRepository trackingEventRepository,
            DeliveryMapper deliveryMapper,
            ApplicationEventPublisher applicationEventPublisher) {
        this(deliveryRepository, trackingEventRepository, deliveryMapper, applicationEventPublisher, (TransporterValidator) null);
    }

    public DeliveryServiceImpl(
            DeliveryRepository deliveryRepository,
            TrackingEventRepository trackingEventRepository,
            DeliveryMapper deliveryMapper,
            ApplicationEventPublisher applicationEventPublisher,
            TransporterValidator transporterValidator) {
        this.deliveryRepository = deliveryRepository;
        this.trackingEventRepository = trackingEventRepository;
        this.deliveryMapper = deliveryMapper;
        this.applicationEventPublisher = applicationEventPublisher;
        this.transporterValidator = transporterValidator;
    }

    @Autowired
    public DeliveryServiceImpl(
            DeliveryRepository deliveryRepository,
            TrackingEventRepository trackingEventRepository,
            DeliveryMapper deliveryMapper,
            ApplicationEventPublisher applicationEventPublisher,
            ObjectProvider<TransporterValidator> transporterValidatorProvider) {
        this(
                deliveryRepository,
                trackingEventRepository,
                deliveryMapper,
                applicationEventPublisher,
                transporterValidatorProvider != null ? transporterValidatorProvider.getIfAvailable() : null
        );
    }

    @Override
    public DeliveryResponse createDelivery(CreateDeliveryRequest request) {
        validateCreateRequest(request);

        if (deliveryRepository.existsByOrderId(request.getOrderId())) {
            throw new DuplicateDeliveryException(
                    "Une livraison existe déjà pour la commande : " + request.getOrderId()
            );
        }

        LocalDateTime now = LocalDateTime.now();
        Delivery delivery = Delivery.builder()
                .orderId(request.getOrderId())
                .clientId(request.getClientId())
                .deliveryAddress(request.getDeliveryAddress().trim())
                .expectedDeliveryDate(request.getExpectedDeliveryDate())
                .status(DeliveryStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();

        TrackingEvent initialEvent = buildTrackingEvent(
                DeliveryStatus.PENDING,
                now,
                "Livraison créée et en attente d'affectation d'un transporteur",
                null
        );
        delivery.addTrackingEvent(initialEvent);

        Delivery savedDelivery = deliveryRepository.save(delivery);
        publishStatusChangedEvent(savedDelivery);
        return deliveryMapper.toDeliveryResponse(savedDelivery);
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryResponse getDeliveryById(UUID deliveryId) {
        Delivery delivery = findDeliveryOrThrow(deliveryId);
        return deliveryMapper.toDeliveryResponse(delivery);
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryResponse getDeliveryByOrderId(UUID orderId) {
        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new DeliveryNotFoundException(
                        "Aucune livraison trouvée pour la commande : " + orderId
                ));
        return deliveryMapper.toDeliveryResponse(delivery);
    }

    @Override
    public DeliveryResponse assignTransporter(UUID deliveryId, AssignTransporterRequest request) {
        return assignTransporter(deliveryId, request, request != null ? request.getTransporterId() : null);
    }

    @Override
    public DeliveryResponse assignTransporter(UUID deliveryId, AssignTransporterRequest request, UUID actorId) {
        if (request == null || request.getTransporterId() == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du transporteur est obligatoire");
        }

        Delivery delivery = findDeliveryOrThrow(deliveryId);

        if (delivery.getTransporterId() != null || delivery.getStatus() != DeliveryStatus.PENDING) {
            throw new InvalidDeliveryOperationException(
                    "Impossible d'affecter un transporteur : la livraison est actuellement au statut "
                            + delivery.getStatus()
            );
        }

        if (transporterValidator != null) {
            transporterValidator.validateTransporter(request.getTransporterId());
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setTransporterId(request.getTransporterId());
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setUpdatedAt(now);

        TrackingEvent assignedEvent = buildTrackingEvent(
                DeliveryStatus.ASSIGNED,
                now,
                "Transporteur affecté à la livraison",
                actorId
        );
        delivery.addTrackingEvent(assignedEvent);

        Delivery updatedDelivery = deliveryRepository.save(delivery);
        publishStatusChangedEvent(updatedDelivery);
        return deliveryMapper.toDeliveryResponse(updatedDelivery);
    }

    @Override
    public DeliveryResponse updateDeliveryStatus(UUID deliveryId, UpdateDeliveryStatusRequest request) {
        return updateDeliveryStatus(deliveryId, request, null);
    }

    @Override
    public DeliveryResponse updateDeliveryStatus(UUID deliveryId, UpdateDeliveryStatusRequest request, UUID actorId) {
        if (request == null || request.getStatus() == null) {
            throw new InvalidDeliveryStatusException("Le statut cible est obligatoire");
        }

        Delivery delivery = findDeliveryOrThrow(deliveryId);
        DeliveryStatus currentStatus = delivery.getStatus();
        DeliveryStatus targetStatus = request.getStatus();

        validateStatusTransition(currentStatus, targetStatus);

        LocalDateTime now = LocalDateTime.now();
        String failureReason = null;

        if (targetStatus == DeliveryStatus.FAILED) {
            if (request.getFailureReason() == null || request.getFailureReason().isBlank()) {
                throw new InvalidDeliveryStatusException(
                        "Une raison d'échec (failureReason) est obligatoire lorsque le statut est FAILED"
                );
            }
            failureReason = request.getFailureReason().trim();
            delivery.setFailureReason(failureReason);
        }

        if (targetStatus == DeliveryStatus.DELIVERED) {
            delivery.setDeliveredAt(now);
        }

        delivery.setStatus(targetStatus);
        delivery.setUpdatedAt(now);

        TrackingEvent statusEvent = buildTrackingEvent(
                targetStatus,
                now,
                buildStatusDescription(targetStatus, failureReason),
                actorId
        );
        delivery.addTrackingEvent(statusEvent);

        Delivery updatedDelivery = deliveryRepository.save(delivery);
        publishStatusChangedEvent(updatedDelivery);
        return deliveryMapper.toDeliveryResponse(updatedDelivery);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackingEventResponse> getDeliveryTracking(UUID deliveryId) {
        if (!deliveryRepository.existsById(deliveryId)) {
            throw new DeliveryNotFoundException("Livraison introuvable avec l'identifiant : " + deliveryId);
        }

        List<TrackingEvent> events = trackingEventRepository.findByDelivery_IdOrderByEventDateAsc(deliveryId);
        return deliveryMapper.toTrackingEventResponseList(events);
    }

    @Override
    @Transactional(readOnly = true)
    public long countActiveDeliveriesByTransporter(UUID transporterId) {
        if (transporterId == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du transporteur est obligatoire");
        }

        return deliveryRepository.countByTransporterIdAndStatusIn(transporterId, ACTIVE_DELIVERY_STATUSES);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeliveryResponse> getAllDeliveries() {
        return deliveryMapper.toDeliveryResponseList(deliveryRepository.findAll());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeliveryResponse> getDeliveriesByClientId(UUID clientId) {
        if (clientId == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du client est obligatoire");
        }

        return deliveryMapper.toDeliveryResponseList(deliveryRepository.findByClientId(clientId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeliveryResponse> getDeliveriesByTransporterId(UUID transporterId) {
        if (transporterId == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du transporteur est obligatoire");
        }

        return deliveryMapper.toDeliveryResponseList(deliveryRepository.findByTransporterId(transporterId));
    }

    @Override
    public DeliveryResponse updateDeliveryInfo(UUID deliveryId, UpdateDeliveryInfoRequest request, UUID actorId) {
        if (request == null || (request.getDeliveryAddress() == null && request.getExpectedDeliveryDate() == null)) {
            throw new InvalidDeliveryUpdateException(
                    "Au moins un champ (deliveryAddress ou expectedDeliveryDate) doit être fourni"
            );
        }

        Delivery delivery = findDeliveryOrThrow(deliveryId);
        if (!EDITABLE_DELIVERY_STATUSES.contains(delivery.getStatus())) {
            throw new InvalidDeliveryOperationException(
                    "Impossible de modifier les informations de livraison au statut " + delivery.getStatus()
                            + " (autorisé uniquement en PENDING ou ASSIGNED)"
            );
        }

        StringBuilder details = new StringBuilder("Informations de livraison mises à jour");
        boolean changed = false;

        if (request.getDeliveryAddress() != null) {
            String trimmedAddress = request.getDeliveryAddress().trim();
            if (trimmedAddress.isEmpty()) {
                throw new InvalidDeliveryUpdateException("L'adresse de livraison ne peut pas être vide");
            }
            if (trimmedAddress.length() > 255) {
                throw new InvalidDeliveryUpdateException("L'adresse de livraison ne doit pas dépasser 255 caractères");
            }
            delivery.setDeliveryAddress(trimmedAddress);
            details.append(" (adresse)");
            changed = true;
        }

        if (request.getExpectedDeliveryDate() != null) {
            if (!request.getExpectedDeliveryDate().isAfter(LocalDateTime.now())) {
                throw new InvalidDeliveryUpdateException("La date de livraison prévue doit être dans le futur");
            }
            delivery.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
            details.append(" (date prévue)");
            changed = true;
        }

        if (!changed) {
            throw new InvalidDeliveryUpdateException("Aucune modification valide fournie");
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setUpdatedAt(now);
        delivery.addTrackingEvent(buildTrackingEvent(delivery.getStatus(), now, details.toString(), actorId));

        Delivery saved = deliveryRepository.save(delivery);
        return deliveryMapper.toDeliveryResponse(saved);
    }

    @Override
    public DeliveryResponse confirmReception(UUID deliveryId, UUID clientId) {
        if (clientId == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du client est obligatoire");
        }

        Delivery delivery = findDeliveryOrThrow(deliveryId);
        if (delivery.getClientId() == null || !delivery.getClientId().equals(clientId)) {
            throw new InvalidDeliveryOperationException(
                    "Impossible de confirmer la réception : cette livraison n'appartient pas au client authentifié"
            );
        }

        if (delivery.getStatus() != DeliveryStatus.IN_TRANSIT) {
            throw new InvalidDeliveryStatusException(
                    "Confirmation de réception refusée : la livraison doit être au statut IN_TRANSIT (statut actuel : "
                            + delivery.getStatus() + ")"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setStatus(DeliveryStatus.DELIVERED);
        delivery.setDeliveredAt(now);
        delivery.setUpdatedAt(now);
        delivery.addTrackingEvent(buildTrackingEvent(
                DeliveryStatus.DELIVERED,
                now,
                "Réception confirmée par le client",
                clientId
        ));

        Delivery updatedDelivery = deliveryRepository.save(delivery);
        publishStatusChangedEvent(updatedDelivery);
        return deliveryMapper.toDeliveryResponse(updatedDelivery);
    }

    private Delivery findDeliveryOrThrow(UUID deliveryId) {
        return deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new DeliveryNotFoundException(
                        "Livraison introuvable avec l'identifiant : " + deliveryId
                ));
    }

    private void publishStatusChangedEvent(Delivery delivery) {
        if (applicationEventPublisher != null && delivery != null) {
            applicationEventPublisher.publishEvent(new DeliveryStatusChangedDomainEvent(
                    delivery.getId(),
                    delivery.getOrderId(),
                    delivery.getStatus(),
                    Instant.now()
            ));
        }
    }

    private void validateCreateRequest(CreateDeliveryRequest request) {
        if (request == null
                || request.getOrderId() == null
                || request.getClientId() == null
                || request.getDeliveryAddress() == null
                || request.getDeliveryAddress().isBlank()
                || request.getExpectedDeliveryDate() == null) {
            throw new InvalidDeliveryStatusException(
                    "Les champs orderId, clientId, deliveryAddress et expectedDeliveryDate sont obligatoires"
            );
        }
    }

    private void validateStatusTransition(DeliveryStatus currentStatus, DeliveryStatus targetStatus) {
        if (TERMINAL_STATUSES.contains(currentStatus)) {
            throw new InvalidDeliveryStatusException(
                    "Transition refusée : le statut actuel " + currentStatus + " est terminal"
            );
        }

        Set<DeliveryStatus> allowedTargets = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, EnumSet.noneOf(DeliveryStatus.class));
        if (!allowedTargets.contains(targetStatus)) {
            throw new InvalidDeliveryStatusException(
                    String.format("Transition de statut non autorisée : %s -> %s", currentStatus, targetStatus)
            );
        }
    }

    private TrackingEvent buildTrackingEvent(
            DeliveryStatus status,
            LocalDateTime eventDate,
            String description,
            UUID updatedBy) {
        return TrackingEvent.builder()
                .status(status)
                .eventDate(eventDate)
                .description(description)
                .updatedBy(updatedBy)
                .build();
    }

    private String buildStatusDescription(DeliveryStatus status, String failureReason) {
        return switch (status) {
            case PENDING -> "Livraison créée et en attente d'affectation";
            case ASSIGNED -> "Livraison affectée à un transporteur";
            case PICKED_UP -> "Colis pris en charge par le transporteur";
            case IN_TRANSIT -> "Livraison en cours d'acheminement";
            case DELIVERED -> "Livraison effectuée avec succès";
            case FAILED -> "Échec de la livraison : " + failureReason;
            case CANCELLED -> "Livraison annulée";
        };
    }

    private static Map<DeliveryStatus, Set<DeliveryStatus>> createAllowedTransitions() {
        Map<DeliveryStatus, Set<DeliveryStatus>> transitions = new EnumMap<>(DeliveryStatus.class);
        // PENDING -> ASSIGNED must go through assignTransporter (PATCH /assign), not PATCH /status.
        transitions.put(DeliveryStatus.PENDING, EnumSet.of(DeliveryStatus.CANCELLED));
        transitions.put(DeliveryStatus.ASSIGNED, EnumSet.of(DeliveryStatus.PICKED_UP, DeliveryStatus.CANCELLED));
        transitions.put(DeliveryStatus.PICKED_UP, EnumSet.of(DeliveryStatus.IN_TRANSIT, DeliveryStatus.FAILED));
        transitions.put(DeliveryStatus.IN_TRANSIT, EnumSet.of(DeliveryStatus.DELIVERED, DeliveryStatus.FAILED));
        transitions.put(DeliveryStatus.DELIVERED, EnumSet.noneOf(DeliveryStatus.class));
        transitions.put(DeliveryStatus.FAILED, EnumSet.noneOf(DeliveryStatus.class));
        transitions.put(DeliveryStatus.CANCELLED, EnumSet.noneOf(DeliveryStatus.class));
        return transitions;
    }
}
