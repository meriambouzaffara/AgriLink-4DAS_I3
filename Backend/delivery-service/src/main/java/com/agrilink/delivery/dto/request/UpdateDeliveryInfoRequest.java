package com.agrilink.delivery.dto.request;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO pour la mise à jour partielle de l'adresse de livraison et/ou de la date prévue
 * tant que la livraison est au statut {@code PENDING} ou {@code ASSIGNED}.
 */
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateDeliveryInfoRequest {

    @Size(max = 255, message = "L'adresse de livraison ne doit pas dépasser 255 caractères")
    private String deliveryAddress;

    @Future(message = "La date de livraison prévue doit être dans le futur")
    private LocalDateTime expectedDeliveryDate;

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public LocalDateTime getExpectedDeliveryDate() {
        return expectedDeliveryDate;
    }

    public void setExpectedDeliveryDate(LocalDateTime expectedDeliveryDate) {
        this.expectedDeliveryDate = expectedDeliveryDate;
    }
}
