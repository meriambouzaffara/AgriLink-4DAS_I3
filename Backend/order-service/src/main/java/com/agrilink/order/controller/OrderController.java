package com.agrilink.order.controller;

import com.agrilink.order.dto.OrderRequest;
import com.agrilink.order.dto.OrderResponse;
import com.agrilink.order.exception.ResourceNotFoundException;
import com.agrilink.order.identity.CustomerIdentityResolver;
import com.agrilink.order.identity.CustomerIdentity;
import com.agrilink.order.service.OrderService;
import com.agrilink.order.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Commandes")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Paramètre ou corps de requête invalide", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Identité absente ou invalide (vérifiée par MS1 en intégration)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "503", description = "Service d'identité MS1 indisponible", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "500", description = "Erreur inattendue", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class OrderController {
    private final OrderService orders;
    private final CustomerIdentityResolver identity;

    public OrderController(OrderService orders, CustomerIdentityResolver identity) {
        this.orders = orders;
        this.identity = identity;
    }

    @PostMapping
    @Operation(summary = "Créer une commande", description = "Crée une commande PENDING avec un id Long interne et un externalOrderId UUID permanent pour MS4. L'adresse facultative remplace l'adresse du profil MS1 ; elle n'est pas renvoyée dans la réponse.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Commande créée ; en-tête Location contenant l'URL de la commande", content = @Content(schema = @Schema(implementation = OrderResponse.class), examples = @ExampleObject(value = "{\"id\":1,\"clientId\":12,\"dateCommande\":\"2026-11-26T12:00:00\",\"montantTotal\":65.000,\"statut\":\"PENDING\",\"lignes\":[{\"id\":1,\"produitId\":101,\"quantite\":10.000,\"prixUnitaire\":5.000,\"sousTotal\":50.000}]}"))),
            @ApiResponse(responseCode = "404", description = "Produit introuvable", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Stock insuffisant ou conflit métier", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Lignes et adresse de livraison facultative", required = true, content = @Content(schema = @Schema(implementation = OrderRequest.class), examples = @ExampleObject(value = "{\"lignes\":[{\"produitId\":101,\"quantite\":10},{\"produitId\":102,\"quantite\":5}],\"deliveryAddress\":\"12 rue des Oliviers, Tunis\"}"))) OrderRequest request, HttpServletRequest httpRequest) {
        CustomerIdentity customer = identity.currentCustomer(httpRequest);
        String address = request.deliveryAddress() == null ? customer.address() : request.deliveryAddress();
        OrderResponse response = orders.createOrder(customer.id(), customer.externalCustomerId(),
                new OrderRequest(request.lignes(), address));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.id()).toUri()).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une commande", description = "Renvoie une commande seulement si elle appartient au client authentifié. Pour valider une réclamation MS7, transmettre le Bearer du client et utiliser l'identifiant interne décimal Long de la commande ; l'UUID externalOrderId est réservé aux échanges MS4.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande trouvée", content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Commande absente ou appartenant à un autre client", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public OrderResponse get(@Parameter(description = "Identifiant de la commande", required = true, example = "1") @PathVariable Long id, HttpServletRequest request) {
        return orders.getOrder(id, identity.currentCustomerId(request));
    }

    @GetMapping("/customer/{id}")
    @Operation(summary = "Historique du client", description = "Renvoie les commandes du client authentifié, de la plus récente à la plus ancienne. Un autre identifiant client donne 404.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Historique, éventuellement vide", content = @Content(array = @ArraySchema(schema = @Schema(implementation = OrderResponse.class)), examples = @ExampleObject(value = "[]"))),
            @ApiResponse(responseCode = "404", description = "Historique d'un autre client", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public List<OrderResponse> history(@Parameter(description = "Identifiant du client authentifié", required = true, example = "12") @PathVariable Long id, HttpServletRequest request) {
        Long customerId = identity.currentCustomerId(request);
        if (!customerId.equals(id)) throw new ResourceNotFoundException("Customer order history not found");
        return orders.getCustomerOrders(customerId);
    }

    @PatchMapping("/{id}/confirm")
    @Tag(name = "Cycle de vie")
    @Operation(summary = "Confirmer une commande", description = "Réserve le stock et fait passer une commande PENDING à CONFIRMED. Avec RabbitMQ, exige un UUID client vérifié par MS1 et une adresse de 1 à 255 caractères, puis publie les UUID externes vers MS4 après commit.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande confirmée", content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Commande absente ou appartenant à un autre client", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Transition interdite ou stock indisponible", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public OrderResponse confirm(@Parameter(description = "Identifiant de la commande", required = true, example = "1") @PathVariable Long id, HttpServletRequest request) {
        CustomerIdentity customer = identity.currentCustomer(request);
        return orders.confirmOrder(id, customer.id(), customer.externalCustomerId());
    }

    @PatchMapping("/{id}/cancel")
    @Tag(name = "Cycle de vie")
    @Operation(summary = "Annuler une commande", description = "Annule une commande PENDING ou CONFIRMED du client ; une réservation existante est libérée. L'annulation après le début de la préparation est refusée.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Commande annulée", content = @Content(schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Commande absente ou appartenant à un autre client", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Transition interdite ou libération du stock impossible", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public OrderResponse cancel(@Parameter(description = "Identifiant de la commande", required = true, example = "1") @PathVariable Long id, HttpServletRequest request) {
        return orders.cancelOrder(id, identity.currentCustomerId(request));
    }
}
