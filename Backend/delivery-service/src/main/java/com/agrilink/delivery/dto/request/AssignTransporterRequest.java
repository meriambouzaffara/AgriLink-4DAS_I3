package com.agrilink.delivery.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * DTO pour la demande d'affectation d'un transporteur à une livraison.
 */
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignTransporterRequest {

    @NotNull(message = "L'identifiant du transporteur est obligatoire")
    private UUID transporterId;

    public UUID getTransporterId() {
        return transporterId;
    }

    public void setTransporterId(UUID transporterId) {
        this.transporterId = transporterId;
    }
}
