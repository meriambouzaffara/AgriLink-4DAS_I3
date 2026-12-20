package com.agrilink.order.controller;

import com.agrilink.order.dto.DevStatusRequest;
import com.agrilink.order.dto.OrderResponse;
import com.agrilink.order.service.OrderService;
import com.agrilink.order.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev-mock & !integration")
@RequestMapping("/api/dev/orders")
@Tag(name = "Développement", description = "Simulations locales disponibles uniquement avec le profil dev-mock.")
public class DevDeliveryController {
    private final OrderService orders;

    public DevDeliveryController(OrderService orders) {
        this.orders = orders;
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Simuler un état de livraison", description = "Met à jour une commande fictive pour démonstration locale ; absent en exécution intégrée.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut mis à jour", content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "Statut ou corps invalide", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Commande absente", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Transition interdite", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public OrderResponse update(@Parameter(description = "Identifiant de la commande", required = true, example = "1") @PathVariable Long id, @Valid @RequestBody @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Nouveau statut de livraison", required = true, content = @Content(schema = @Schema(implementation = DevStatusRequest.class), examples = @ExampleObject(value = "{\"statut\":\"IN_PREPARATION\"}"))) DevStatusRequest request) {
        return orders.updateDeliveryStatus(id, request.statut());
    }
}
