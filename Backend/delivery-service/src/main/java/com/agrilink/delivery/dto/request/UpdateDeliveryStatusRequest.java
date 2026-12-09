package com.agrilink.delivery.dto.request;

import com.agrilink.delivery.enums.DeliveryStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;

/**
 * DTO pour la demande de modification du statut d'une livraison.
 */
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateDeliveryStatusRequest {

    @NotNull(message = "Le statut de livraison est obligatoire")
    private DeliveryStatus status;

    @Size(max = 255, message = "La raison d'échec ne doit pas dépasser 255 caractères")
    private String failureReason;

    public DeliveryStatus getStatus() {
        return status;
    }

    public void setStatus(DeliveryStatus status) {
        this.status = status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }
}
