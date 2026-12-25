package com.agrilink.delivery.security;

import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.enums.DeliveryStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Centralise les contrôles d'autorisation RBAC et de propriété UUID (Keycloak {@code sub})
 * pour les endpoints REST du microservice MS4.
 */
@Component
public class DeliverySecurityService {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_CLIENT = "ROLE_CLIENT";
    public static final String ROLE_TRANSPORTEUR = "ROLE_TRANSPORTEUR";

    private static final Set<DeliveryStatus> TRANSPORTER_ALLOWED_TARGET_STATUSES = EnumSet.of(
            DeliveryStatus.PICKED_UP,
            DeliveryStatus.IN_TRANSIT,
            DeliveryStatus.DELIVERED,
            DeliveryStatus.FAILED
    );

    public boolean hasRole(Authentication authentication, String roleAuthority) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> roleAuthority.equals(authority.getAuthority()));
    }

    public UUID extractAuthenticatedUserUuid(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AccessDeniedException("Accès refusé : identité JWT absente ou invalide");
        }
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new AccessDeniedException("Accès refusé : claim 'sub' manquant dans le jeton JWT");
        }
        try {
            return UUID.fromString(subject.trim());
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("Accès refusé : le sujet JWT (sub) n'est pas un UUID valide");
        }
    }

    public UUID extractAuthenticatedUserUuidOrNull(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return null;
        }
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(subject.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public void assertCanViewDelivery(Authentication authentication, DeliveryResponse delivery) {
        if (hasRole(authentication, ROLE_ADMIN)) {
            return;
        }

        UUID userId = extractAuthenticatedUserUuid(authentication);

        if (hasRole(authentication, ROLE_CLIENT)
                && delivery.getClientId() != null
                && delivery.getClientId().equals(userId)) {
            return;
        }

        if (hasRole(authentication, ROLE_TRANSPORTEUR)
                && delivery.getTransporterId() != null
                && delivery.getTransporterId().equals(userId)) {
            return;
        }

        throw new AccessDeniedException("Accès refusé : vous n'êtes pas autorisé à consulter cette livraison");
    }

    public void assertCanUpdateStatus(
            Authentication authentication,
            DeliveryResponse delivery,
            DeliveryStatus targetStatus) {
        if (hasRole(authentication, ROLE_ADMIN)) {
            return;
        }

        if (!hasRole(authentication, ROLE_TRANSPORTEUR)) {
            throw new AccessDeniedException(
                    "Accès refusé : rôle insuffisant pour modifier le statut d'une livraison"
            );
        }

        UUID transporterId = extractAuthenticatedUserUuid(authentication);
        if (delivery.getTransporterId() == null || !delivery.getTransporterId().equals(transporterId)) {
            throw new AccessDeniedException(
                    "Accès refusé : cette livraison n'est pas affectée à votre compte transporteur"
            );
        }

        if (targetStatus == null || !TRANSPORTER_ALLOWED_TARGET_STATUSES.contains(targetStatus)) {
            throw new AccessDeniedException(
                    "Accès refusé : seul un administrateur peut définir le statut " + targetStatus
            );
        }
    }

    public void assertCanAccessTransporterActiveCount(Authentication authentication, UUID transporterId) {
        if (hasRole(authentication, ROLE_ADMIN)) {
            return;
        }

        if (!hasRole(authentication, ROLE_TRANSPORTEUR)) {
            throw new AccessDeniedException(
                    "Accès refusé : rôle insuffisant pour consulter le compteur de livraisons actives"
            );
        }

        UUID authenticatedId = extractAuthenticatedUserUuid(authentication);
        if (!authenticatedId.equals(transporterId)) {
            throw new AccessDeniedException(
                    "Accès refusé : vous ne pouvez consulter que votre propre compteur de livraisons actives"
            );
        }
    }

    public void assertCanListClientDeliveries(Authentication authentication, UUID clientId) {
        if (hasRole(authentication, ROLE_ADMIN)) {
            return;
        }

        if (!hasRole(authentication, ROLE_CLIENT)) {
            throw new AccessDeniedException(
                    "Accès refusé : rôle insuffisant pour consulter les livraisons d'un client"
            );
        }

        UUID authenticatedId = extractAuthenticatedUserUuid(authentication);
        if (!authenticatedId.equals(clientId)) {
            throw new AccessDeniedException(
                    "Accès refusé : vous ne pouvez consulter que vos propres livraisons"
            );
        }
    }

    public void assertCanListTransporterDeliveries(Authentication authentication, UUID transporterId) {
        if (hasRole(authentication, ROLE_ADMIN)) {
            return;
        }

        if (!hasRole(authentication, ROLE_TRANSPORTEUR)) {
            throw new AccessDeniedException(
                    "Accès refusé : rôle insuffisant pour consulter les livraisons d'un transporteur"
            );
        }

        UUID authenticatedId = extractAuthenticatedUserUuid(authentication);
        if (!authenticatedId.equals(transporterId)) {
            throw new AccessDeniedException(
                    "Accès refusé : vous ne pouvez consulter que vos propres livraisons affectées"
            );
        }
    }

    public UUID assertCanConfirmReception(Authentication authentication, DeliveryResponse delivery) {
        if (!hasRole(authentication, ROLE_CLIENT)) {
            throw new AccessDeniedException(
                    "Accès refusé : seul le client propriétaire peut confirmer la réception d'une livraison"
            );
        }

        UUID clientId = extractAuthenticatedUserUuid(authentication);
        if (delivery.getClientId() == null || !delivery.getClientId().equals(clientId)) {
            throw new AccessDeniedException(
                    "Accès refusé : vous ne pouvez confirmer la réception que de vos propres livraisons"
            );
        }
        return clientId;
    }
}
