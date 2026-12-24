package com.agrilink.delivery.service;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryInfoRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;

import java.util.List;
import java.util.UUID;

/**
 * Interface définissant les opérations métier de gestion des livraisons (MS4).
 */
public interface DeliveryService {

    DeliveryResponse createDelivery(CreateDeliveryRequest request);

    DeliveryResponse getDeliveryById(UUID deliveryId);

    DeliveryResponse getDeliveryByOrderId(UUID orderId);

    DeliveryResponse assignTransporter(UUID deliveryId, AssignTransporterRequest request);

    DeliveryResponse assignTransporter(UUID deliveryId, AssignTransporterRequest request, UUID actorId);

    DeliveryResponse updateDeliveryStatus(UUID deliveryId, UpdateDeliveryStatusRequest request);

    DeliveryResponse updateDeliveryStatus(UUID deliveryId, UpdateDeliveryStatusRequest request, UUID actorId);

    List<TrackingEventResponse> getDeliveryTracking(UUID deliveryId);

    long countActiveDeliveriesByTransporter(UUID transporterId);

    List<DeliveryResponse> getAllDeliveries();

    List<DeliveryResponse> getDeliveriesByClientId(UUID clientId);

    List<DeliveryResponse> getDeliveriesByTransporterId(UUID transporterId);

    DeliveryResponse updateDeliveryInfo(UUID deliveryId, UpdateDeliveryInfoRequest request, UUID actorId);

    DeliveryResponse confirmReception(UUID deliveryId, UUID clientId);
}
