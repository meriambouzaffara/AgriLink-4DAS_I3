package com.agrilink.order.dto;

import com.agrilink.order.entity.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        @Schema(description = "Identifiant de la commande", example = "1")
        Long id,
        @Schema(description = "Identifiant du client propriétaire", example = "12")
        Long clientId,
        @Schema(description = "Date de création locale", example = "2026-11-26T12:00:00")
        LocalDateTime dateCommande,
        @Schema(description = "Montant total figé en TND", example = "65.000")
        BigDecimal montantTotal,
        @Schema(description = "PENDING : en attente ; CONFIRMED : confirmée ; IN_PREPARATION : en préparation ; SHIPPED : expédiée ; DELIVERED : livrée ; CANCELLED : annulée")
        OrderStatus statut,
        @Schema(description = "Lignes et prix figés de la commande")
        List<OrderItemResponse> lignes,
        @Schema(description = "Référence UUID permanente de la commande pour MS4 ; les routes MS3 continuent d'utiliser id", example = "7f72392a-92b4-43ef-b928-8311576b1001")
        UUID externalOrderId
) {
    public OrderResponse(Long id, Long clientId, LocalDateTime dateCommande, BigDecimal montantTotal,
                         OrderStatus statut, List<OrderItemResponse> lignes) {
        this(id, clientId, dateCommande, montantTotal, statut, lignes, null);
    }
}
