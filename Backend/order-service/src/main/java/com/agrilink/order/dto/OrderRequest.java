package com.agrilink.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record OrderRequest(
        @Schema(description = "Lignes de la commande, au moins une", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty List<@NotNull @Valid OrderItemRequest> lignes,
        @Schema(description = "Adresse de livraison facultative (1 à 500 caractères imprimables). En intégration, l'adresse du profil MS1 sert de valeur par défaut.", example = "12 rue des Oliviers, Tunis")
        String deliveryAddress
) {
    public OrderRequest(List<OrderItemRequest> lignes) {
        this(lignes, null);
    }
}
