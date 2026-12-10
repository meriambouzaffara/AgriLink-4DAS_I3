package com.agrilink.usermanagementservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/**
 * Client OpenFeign pour communiquer avec le microservice MS4 (delivery-service)
 * via la decouverte de services Eureka, sans URL ni port en dur.
 */
@FeignClient(name = "delivery-service")
public interface DeliveryClient {

    /**
     * Retourne le nombre de livraisons actives (ASSIGNED, PICKED_UP, IN_TRANSIT)
     * affectees au transporteur identifie par son identifiant Keycloak (UUID).
     */
    @GetMapping("/api/ms4/deliveries/transporter/{transporterId}/active-count")
    Long countActiveDeliveriesByTransporter(@PathVariable("transporterId") UUID transporterId);
}
