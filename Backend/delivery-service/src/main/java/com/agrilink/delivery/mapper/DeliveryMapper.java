package com.agrilink.delivery.mapper;

import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.entity.TrackingEvent;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Mapper responsable de la conversion entre les entités JPA et les DTO de réponse.
 */
@Component
public class DeliveryMapper {

    public DeliveryResponse toDeliveryResponse(Delivery delivery) {
        if (delivery == null) {
            return null;
        }
        return DeliveryResponse.builder()
                .id(delivery.getId())
                .orderId(delivery.getOrderId())
                .clientId(delivery.getClientId())
                .transporterId(delivery.getTransporterId())
                .deliveryAddress(delivery.getDeliveryAddress())
                .expectedDeliveryDate(delivery.getExpectedDeliveryDate())
                .status(delivery.getStatus())
                .createdAt(delivery.getCreatedAt())
                .updatedAt(delivery.getUpdatedAt())
                .deliveredAt(delivery.getDeliveredAt())
                .failureReason(delivery.getFailureReason())
                .build();
    }

    public List<DeliveryResponse> toDeliveryResponseList(List<Delivery> deliveries) {
        return deliveries.stream()
                .map(this::toDeliveryResponse)
                .toList();
    }

    public TrackingEventResponse toTrackingEventResponse(TrackingEvent event) {
        if (event == null) {
            return null;
        }
        return TrackingEventResponse.builder()
                .id(event.getId())
                .status(event.getStatus())
                .eventDate(event.getEventDate())
                .description(event.getDescription())
                .updatedBy(event.getUpdatedBy())
                .build();
    }

    public List<TrackingEventResponse> toTrackingEventResponseList(List<TrackingEvent> events) {
        return events.stream()
                .map(this::toTrackingEventResponse)
                .toList();
    }
}
