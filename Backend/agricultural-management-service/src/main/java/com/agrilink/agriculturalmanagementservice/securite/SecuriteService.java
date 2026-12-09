package com.agrilink.agriculturalmanagementservice.securite;

import com.agrilink.agriculturalmanagementservice.dto.UserMS1ResponseDTO;
import com.agrilink.agriculturalmanagementservice.dto.UtilisateurDTO;
import com.agrilink.agriculturalmanagementservice.exception.AccesInterditException;
import com.agrilink.agriculturalmanagementservice.openfeign.UserManagementClient;
import feign.FeignException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

@Service
public class SecuriteService {

    public static final String ROLE_AGRICULTEUR = "AGRICULTEUR";
    private static final String ATTR_UTILISATEUR_CONNECTE = SecuriteService.class.getName() + ".UTILISATEUR_CONNECTE";

    private final UserManagementClient userManagementClient;

    public SecuriteService(UserManagementClient userManagementClient) {
        this.userManagementClient = userManagementClient;
    }

    /**
     * Récupère l'utilisateur connecté via OpenFeign auprès de MS1 (user-management-service)
     * à partir du jeton JWT transmis dans l'en-tête Authorization.
     *
     * @return UtilisateurDTO
     * @throws AccesInterditException si aucun utilisateur n'est authentifié
     */
    public UtilisateurDTO obtenirUtilisateurConnecte() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new AccesInterditException("Accès refusé : aucun contexte de requête HTTP actif");
        }

        Object cached = attributes.getAttribute(ATTR_UTILISATEUR_CONNECTE, RequestAttributes.SCOPE_REQUEST);
        if (cached instanceof UtilisateurDTO utilisateur) {
            return utilisateur;
        }

        HttpServletRequest request = attributes.getRequest();
        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new AccesInterditException("Accès refusé : jeton d'authentification manquant dans la requête");
        }

        try {
            UserMS1ResponseDTO userMs1 = userManagementClient.getConnectedUser(authorizationHeader);
            if (userMs1 == null || userMs1.keycloakId() == null || userMs1.keycloakId().isBlank()) {
                throw new AccesInterditException("Accès refusé : profil utilisateur introuvable dans MS1");
            }
            if ("INACTIVE".equalsIgnoreCase(userMs1.status())) {
                throw new AccesInterditException("Accès refusé : le compte utilisateur est inactif");
            }

            UUID agriculteurId = UUID.fromString(userMs1.keycloakId().trim());
            UtilisateurDTO resolved = new UtilisateurDTO(agriculteurId, userMs1.userRole());
            attributes.setAttribute(ATTR_UTILISATEUR_CONNECTE, resolved, RequestAttributes.SCOPE_REQUEST);
            return resolved;
        } catch (FeignException ex) {
            throw new AccesInterditException("Accès refusé : impossible d'authentifier l'utilisateur auprès de MS1 (" + ex.status() + ")");
        } catch (IllegalArgumentException ex) {
            throw new AccesInterditException("Accès refusé : identifiant utilisateur MS1 invalide");
        }
    }

    /**
     * Vérifie que l'utilisateur connecté possède bien le rôle AGRICULTEUR.
     */
    public void validerRoleAgriculteur() {
        UtilisateurDTO utilisateur = obtenirUtilisateurConnecte();
        String role = utilisateur.role();
        if (role == null) {
            throw new AccesInterditException("Accès refusé : rôle utilisateur non défini");
        }

        String roleNormalise = role.toUpperCase().replace("ROLE_", "");
        if (!ROLE_AGRICULTEUR.equalsIgnoreCase(roleNormalise)) {
            throw new AccesInterditException("Accès refusé : rôle AGRICULTEUR requis pour cette opération");
        }
    }

    /**
     * Récupère l'identifiant (UUID) de l'agriculteur connecté après vérification du rôle AGRICULTEUR.
     *
     * @return UUID de l'agriculteur connecté
     */
    public UUID obtenirAgriculteurConnecteId() {
        validerRoleAgriculteur();
        return obtenirUtilisateurConnecte().id();
    }

    /**
     * Vérifie que l'utilisateur connecté est un AGRICULTEUR et qu'il est bien
     * le propriétaire de la ressource concernée.
     *
     * @param agriculteurIdAttendu l'identifiant de l'agriculteur propriétaire de la ressource
     */
    public void validerAccesAgriculteur(UUID agriculteurIdAttendu) {
        validerRoleAgriculteur();
        UtilisateurDTO utilisateur = obtenirUtilisateurConnecte();
        if (agriculteurIdAttendu == null || !agriculteurIdAttendu.equals(utilisateur.id())) {
            throw new AccesInterditException("Accès refusé : vous ne pouvez manipuler que vos propres ressources");
        }
    }
}
