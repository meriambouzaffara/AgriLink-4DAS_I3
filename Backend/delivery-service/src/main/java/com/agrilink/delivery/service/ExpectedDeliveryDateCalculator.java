package com.agrilink.delivery.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Calcule la date de livraison prévue par défaut pour les livraisons créées via l'intégration RabbitMQ.
 */
@Component
public class ExpectedDeliveryDateCalculator {

    private final int defaultDays;
    private final ZoneId zoneId;

    public ExpectedDeliveryDateCalculator(
            @Value("${delivery.expected-delivery.default-days:3}") int defaultDays,
            @Value("${delivery.expected-delivery.timezone:UTC}") String timezone) {
        if (defaultDays <= 0) {
            throw new IllegalArgumentException("delivery.expected-delivery.default-days doit être strictement positif");
        }
        this.defaultDays = defaultDays;
        this.zoneId = ZoneId.of(timezone);
    }

    /**
     * Retourne une date future basée sur le délai configuré et le fuseau horaire documenté.
     */
    public LocalDateTime calculateDefaultExpectedDeliveryDate() {
        return LocalDateTime.now(zoneId).plusDays(defaultDays);
    }

    public int getDefaultDays() {
        return defaultDays;
    }

    public ZoneId getZoneId() {
        return zoneId;
    }
}
