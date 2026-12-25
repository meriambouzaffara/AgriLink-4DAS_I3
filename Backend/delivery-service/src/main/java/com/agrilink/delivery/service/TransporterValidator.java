package com.agrilink.delivery.service;

import com.agrilink.delivery.client.UserManagementClient;
import com.agrilink.delivery.dto.external.UserSummaryResponse;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.TransporterNotFoundException;
import com.agrilink.delivery.exception.UserServiceUnavailableException;
import feign.FeignException;
import feign.RetryableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Valide un transporteur auprès de MS1 (user-management-service) avant son affectation à une livraison :
 * existence, correspondance d'UUID Keycloak, statut {@code ACTIVE} et rôle {@code TRANSPORTEUR}.
 */
@Service
public class TransporterValidator {

    private static final Logger log = LoggerFactory.getLogger(TransporterValidator.class);
    private static final String REQUIRED_ROLE = "TRANSPORTEUR";
    private static final String REQUIRED_STATUS = "ACTIVE";

    private final UserManagementClient userManagementClient;

    public TransporterValidator(UserManagementClient userManagementClient) {
        this.userManagementClient = userManagementClient;
    }

    public void validateTransporter(UUID transporterId) {
        if (transporterId == null) {
            throw new InvalidDeliveryOperationException("L'identifiant du transporteur est obligatoire");
        }

        UserSummaryResponse user;
        try {
            user = userManagementClient.getUserSummaryByKeycloakId(transporterId.toString());
        } catch (FeignException.NotFound ex) {
            throw new TransporterNotFoundException(
                    "Transporteur introuvable dans MS1 pour l'identifiant Keycloak : " + transporterId
            );
        } catch (FeignException.Unauthorized | FeignException.Forbidden ex) {
            log.warn("Accès refusé par MS1 lors de la validation du transporteur {} (HTTP {})",
                    transporterId, ex.status());
            throw new UserServiceUnavailableException(
                    "Impossible de valider le transporteur auprès de MS1 : autorisation refusée", ex
            );
        } catch (RetryableException ex) {
            log.error("Timeout ou erreur réseau lors de la validation du transporteur {} auprès de MS1", transporterId, ex);
            throw new UserServiceUnavailableException(
                    "Le service utilisateur (MS1) est temporairement indisponible pour valider le transporteur", ex
            );
        } catch (FeignException ex) {
            log.error("Erreur MS1 (HTTP {}) lors de la validation du transporteur {}", ex.status(), transporterId, ex);
            throw new UserServiceUnavailableException(
                    "Le service utilisateur (MS1) est temporairement indisponible pour valider le transporteur", ex
            );
        }

        if (user == null) {
            throw new TransporterNotFoundException(
                    "Transporteur introuvable dans MS1 pour l'identifiant Keycloak : " + transporterId
            );
        }

        UUID returnedKeycloakId;
        try {
            returnedKeycloakId = user.keycloakId() != null ? UUID.fromString(user.keycloakId().trim()) : null;
        } catch (IllegalArgumentException ex) {
            throw new InvalidDeliveryOperationException(
                    "L'identifiant retourné par MS1 n'est pas un UUID Keycloak valide"
            );
        }
        if (returnedKeycloakId == null || !returnedKeycloakId.equals(transporterId)) {
            throw new InvalidDeliveryOperationException(
                    "Incohérence d'identifiant Keycloak retourné par MS1 pour le transporteur : " + transporterId
            );
        }

        if (user.status() == null || !REQUIRED_STATUS.equalsIgnoreCase(user.status().trim())) {
            throw new InvalidDeliveryOperationException(
                    "Impossible d'affecter ce transporteur : son compte n'est pas actif (statut : " + user.status() + ")"
            );
        }

        if (user.userRole() == null || !REQUIRED_ROLE.equalsIgnoreCase(user.userRole().trim())) {
            throw new InvalidDeliveryOperationException(
                    "Impossible d'affecter cet utilisateur : le rôle TRANSPORTEUR est requis (rôle actuel : " + user.userRole() + ")"
            );
        }
    }
}
