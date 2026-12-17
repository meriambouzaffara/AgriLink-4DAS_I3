package com.agrilink.delivery.controller;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.service.DeliveryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST exposant les opérations de gestion et de suivi des livraisons (MS4).
 */
@RestController
@RequestMapping("/api/ms4/deliveries")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    public ResponseEntity<DeliveryResponse> createDelivery(@Valid @RequestBody CreateDeliveryRequest request) {
        DeliveryResponse response = deliveryService.createDelivery(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<DeliveryResponse> getDeliveryById(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDeliveryById(id));
    }

    @GetMapping("/order/{orderId}")
    public ResponseEntity<DeliveryResponse> getDeliveryByOrderId(@PathVariable UUID orderId) {
        return ResponseEntity.ok(deliveryService.getDeliveryByOrderId(orderId));
    }

    @PatchMapping("/{id}/assign")
    public ResponseEntity<DeliveryResponse> assignTransporter(
            @PathVariable UUID id,
            @Valid @RequestBody AssignTransporterRequest request) {
        return ResponseEntity.ok(deliveryService.assignTransporter(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<DeliveryResponse> updateDeliveryStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryStatusRequest request) {
        return ResponseEntity.ok(deliveryService.updateDeliveryStatus(id, request));
    }

    @GetMapping("/{id}/tracking")
    public ResponseEntity<List<TrackingEventResponse>> getDeliveryTracking(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDeliveryTracking(id));
    }

    @GetMapping("/transporter/{transporterId}/active-count")
    public ResponseEntity<Long> countActiveDeliveriesByTransporter(@PathVariable UUID transporterId) {
        return ResponseEntity.ok(deliveryService.countActiveDeliveriesByTransporter(transporterId));
    }
}
