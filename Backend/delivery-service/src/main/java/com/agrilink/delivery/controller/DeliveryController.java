package com.agrilink.delivery.controller;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryInfoRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.security.DeliverySecurityService;
import com.agrilink.delivery.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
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
@Tag(name = "Deliveries", description = "Gestion, affectation, suivi et listing des livraisons (MS4)")
@SecurityRequirement(name = "bearerAuth")
public class DeliveryController {

    private final DeliveryService deliveryService;
    private final DeliverySecurityService deliverySecurityService;

    public DeliveryController(
            DeliveryService deliveryService,
            DeliverySecurityService deliverySecurityService) {
        this.deliveryService = deliveryService;
        this.deliverySecurityService = deliverySecurityService;
    }

    @Operation(summary = "Créer une livraison (ADMIN uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Livraison créée"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
            @ApiResponse(responseCode = "409", description = "Une livraison existe déjà pour cette commande")
    })
    @PostMapping
    public ResponseEntity<DeliveryResponse> createDelivery(@Valid @RequestBody CreateDeliveryRequest request) {
        DeliveryResponse response = deliveryService.createDelivery(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Consulter une livraison par UUID (ADMIN, CLIENT propriétaire ou TRANSPORTEUR affecté)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Livraison trouvée"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable")
    })
    @GetMapping("/{id}")
    public ResponseEntity<DeliveryResponse> getDeliveryById(
            @PathVariable UUID id,
            Authentication authentication) {
        DeliveryResponse delivery = deliveryService.getDeliveryById(id);
        deliverySecurityService.assertCanViewDelivery(authentication, delivery);
        return ResponseEntity.ok(delivery);
    }

    @Operation(summary = "Consulter la livraison associée à une commande (ADMIN, CLIENT propriétaire ou TRANSPORTEUR affecté)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Livraison trouvée"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable")
    })
    @GetMapping("/order/{orderId}")
    public ResponseEntity<DeliveryResponse> getDeliveryByOrderId(
            @PathVariable UUID orderId,
            Authentication authentication) {
        DeliveryResponse delivery = deliveryService.getDeliveryByOrderId(orderId);
        deliverySecurityService.assertCanViewDelivery(authentication, delivery);
        return ResponseEntity.ok(delivery);
    }

    @Operation(summary = "Modifier l'adresse ou la date prévue en PENDING/ASSIGNED (ADMIN uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Informations mises à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou aucun champ fourni"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable"),
            @ApiResponse(responseCode = "409", description = "Livraison déjà récupérée ou terminée")
    })
    @PatchMapping("/{id}")
    public ResponseEntity<DeliveryResponse> updateDeliveryInfo(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryInfoRequest request,
            Authentication authentication) {
        UUID actorId = deliverySecurityService.extractAuthenticatedUserUuidOrNull(authentication);
        return ResponseEntity.ok(deliveryService.updateDeliveryInfo(id, request, actorId));
    }

    @Operation(summary = "Affecter un transporteur validé via MS1 (ADMIN uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Transporteur affecté"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
            @ApiResponse(responseCode = "404", description = "Livraison ou transporteur introuvable"),
            @ApiResponse(responseCode = "409", description = "Livraison déjà affectée ou transporteur inactif/rôle invalide"),
            @ApiResponse(responseCode = "503", description = "Service utilisateur MS1 indisponible")
    })
    @PatchMapping("/{id}/assign")
    public ResponseEntity<DeliveryResponse> assignTransporter(
            @PathVariable UUID id,
            @Valid @RequestBody AssignTransporterRequest request,
            Authentication authentication) {
        UUID actorId = deliverySecurityService.extractAuthenticatedUserUuidOrNull(authentication);
        return ResponseEntity.ok(deliveryService.assignTransporter(id, request, actorId));
    }

    @Operation(summary = "Mettre à jour le statut (ADMIN ou TRANSPORTEUR affecté ; CANCELLED/PENDING/ASSIGNED réservés ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut mis à jour"),
            @ApiResponse(responseCode = "400", description = "Requête invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé ou statut interdit au transporteur"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable"),
            @ApiResponse(responseCode = "409", description = "Transition de statut invalide ou failureReason manquant")
    })
    @PatchMapping("/{id}/status")
    public ResponseEntity<DeliveryResponse> updateDeliveryStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryStatusRequest request,
            Authentication authentication) {
        DeliveryResponse delivery = deliveryService.getDeliveryById(id);
        deliverySecurityService.assertCanUpdateStatus(authentication, delivery, request.getStatus());
        UUID actorId = deliverySecurityService.extractAuthenticatedUserUuidOrNull(authentication);
        return ResponseEntity.ok(deliveryService.updateDeliveryStatus(id, request, actorId));
    }

    @Operation(summary = "Confirmer la réception d'une livraison IN_TRANSIT (CLIENT propriétaire uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Réception confirmée, statut passé à DELIVERED"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Réservé au client propriétaire"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable"),
            @ApiResponse(responseCode = "409", description = "Livraison non en statut IN_TRANSIT")
    })
    @PatchMapping("/{id}/confirm-reception")
    public ResponseEntity<DeliveryResponse> confirmReception(
            @PathVariable UUID id,
            Authentication authentication) {
        DeliveryResponse delivery = deliveryService.getDeliveryById(id);
        UUID clientId = deliverySecurityService.assertCanConfirmReception(authentication, delivery);
        return ResponseEntity.ok(deliveryService.confirmReception(id, clientId));
    }

    @Operation(summary = "Consulter l'historique de suivi d'une livraison (ADMIN, CLIENT propriétaire ou TRANSPORTEUR affecté)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Historique retourné"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé"),
            @ApiResponse(responseCode = "404", description = "Livraison introuvable")
    })
    @GetMapping("/{id}/tracking")
    public ResponseEntity<List<TrackingEventResponse>> getDeliveryTracking(
            @PathVariable UUID id,
            Authentication authentication) {
        DeliveryResponse delivery = deliveryService.getDeliveryById(id);
        deliverySecurityService.assertCanViewDelivery(authentication, delivery);
        return ResponseEntity.ok(deliveryService.getDeliveryTracking(id));
    }

    @Operation(
            summary = "Compter les livraisons actives d'un transporteur (sans JWT pour appel interne MS1 ; si JWT fourni : ADMIN ou TRANSPORTEUR propriétaire)",
            description = "Exception ciblée pour la compatibilité OpenFeign MS1 -> MS4 tant que MS1 ne propage pas le jeton Bearer. "
                    + "Tout appel passant par l'API Gateway reste authentifié par JWT. "
                    + "Si un JWT est présent, les contrôles de rôle ADMIN et de propriété TRANSPORTEUR s'appliquent."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Compteur retourné"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "JWT invalide ou expiré"),
            @ApiResponse(responseCode = "403", description = "Accès refusé pour le JWT fourni")
    })
    @GetMapping("/transporter/{transporterId}/active-count")
    public ResponseEntity<Long> countActiveDeliveriesByTransporter(
            @PathVariable UUID transporterId,
            Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt) {
            deliverySecurityService.assertCanAccessTransporterActiveCount(authentication, transporterId);
        }
        return ResponseEntity.ok(deliveryService.countActiveDeliveriesByTransporter(transporterId));
    }

    @Operation(summary = "Lister toutes les livraisons (ADMIN uniquement)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des livraisons"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    })
    @GetMapping
    public ResponseEntity<List<DeliveryResponse>> getAllDeliveries() {
        return ResponseEntity.ok(deliveryService.getAllDeliveries());
    }

    @Operation(summary = "Lister les livraisons d'un client (ADMIN ou CLIENT propriétaire)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des livraisons du client"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé")
    })
    @GetMapping("/client/{clientId}")
    public ResponseEntity<List<DeliveryResponse>> getDeliveriesByClientId(
            @PathVariable UUID clientId,
            Authentication authentication) {
        deliverySecurityService.assertCanListClientDeliveries(authentication, clientId);
        return ResponseEntity.ok(deliveryService.getDeliveriesByClientId(clientId));
    }

    @Operation(summary = "Lister les livraisons affectées à un transporteur (ADMIN ou TRANSPORTEUR propriétaire)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des livraisons du transporteur"),
            @ApiResponse(responseCode = "400", description = "UUID invalide"),
            @ApiResponse(responseCode = "401", description = "Non authentifié"),
            @ApiResponse(responseCode = "403", description = "Accès refusé")
    })
    @GetMapping("/transporter/{transporterId}")
    public ResponseEntity<List<DeliveryResponse>> getDeliveriesByTransporterId(
            @PathVariable UUID transporterId,
            Authentication authentication) {
        deliverySecurityService.assertCanListTransporterDeliveries(authentication, transporterId);
        return ResponseEntity.ok(deliveryService.getDeliveriesByTransporterId(transporterId));
    }
}
