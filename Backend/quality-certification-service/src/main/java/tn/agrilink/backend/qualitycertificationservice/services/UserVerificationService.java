package tn.agrilink.backend.qualitycertificationservice.services;

import feign.FeignException;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tn.agrilink.backend.qualitycertificationservice.dto.UserRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.exception.ForbiddenException;
import tn.agrilink.backend.qualitycertificationservice.exception.ResourceNotFoundException;
import tn.agrilink.backend.qualitycertificationservice.exception.ServiceUnavailableException;
import tn.agrilink.backend.qualitycertificationservice.exception.UnauthorizedException;
import tn.agrilink.backend.qualitycertificationservice.openfeign.UserManagementClient;

/**
 * Service centralise qui verifie synchrone-ment aupres de MS1 (via OpenFeign)
 * que l'utilisateur authentifie existe, possede le statut ACTIVE et le role
 * RESPONSABLE_QUALITE, puis expose son identifiant numerique verifie.
 */
@Service
public class UserVerificationService {

    public static final String REQUIRED_ROLE = "RESPONSABLE_QUALITE";
    private static final String ACTIVE_STATUS = "ACTIVE";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String MS1_PROFILE_MISSING_HINT = "Aucun profil trouve";
    private static final String VERIFIED_USER_ATTR =
            UserVerificationService.class.getName() + ".VERIFIED_USER";

    private final UserManagementClient userManagementClient;

    public UserVerificationService(@Lazy UserManagementClient userManagementClient) {
        this.userManagementClient = userManagementClient;
    }

    /**
     * Verifie l'utilisateur courant aupres de MS1 et retourne son profil complet.
     * Le profil verifie est mis en cache pour la duree de la requete HTTP courante
     * afin d'eviter des appels redondants vers MS1.
     */
    public UserRemoteDTO verifyResponsableQualite() {
        UserRemoteDTO cachedUser = getCachedVerifiedUser();
        if (cachedUser != null) {
            return cachedUser;
        }

        validateBearerHeaderPresent();
        UserRemoteDTO remoteUser = fetchCurrentUserFromMs1();
        validateVerifiedUser(remoteUser);

        cacheVerifiedUserInRequest(remoteUser);
        return remoteUser;
    }

    /**
     * Retourne le {@code Long id} verifie de l'utilisateur authentifie dans MS1,
     * a enregistrer comme {@code idResponsable} dans les entites MS6.
     */
    public Long getVerifiedResponsableId() {
        return verifyResponsableQualite().getId();
    }

    private void validateBearerHeaderPresent() {
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        if (!(requestAttributes instanceof ServletRequestAttributes servletAttributes)) {
            throw new UnauthorizedException("Contexte de requete HTTP absent : authentification requise.");
        }

        String authorizationHeader = servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new UnauthorizedException("Jeton JWT absent dans l'en-tete Authorization.");
        }

        String trimmed = authorizationHeader.trim();
        if (!trimmed.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
                || trimmed.substring(BEARER_PREFIX.length()).trim().isEmpty()) {
            throw new UnauthorizedException("Format d'en-tete Authorization invalide : jeton Bearer requis.");
        }
    }

    private UserRemoteDTO fetchCurrentUserFromMs1() {
        try {
            return userManagementClient.getCurrentUser();
        } catch (FeignException ex) {
            throw translateMs1Exception(ex);
        } catch (RuntimeException ex) {
            throw new ServiceUnavailableException(
                    "Le service MS1 (User Management) est indisponible. Reessayez plus tard."
            );
        }
    }

    private RuntimeException translateMs1Exception(FeignException ex) {
        int status = ex.status();
        if (status == 401) {
            return new UnauthorizedException("Jeton JWT invalide, expire ou compte utilisateur desactive.");
        }
        if (status == 404) {
            return new ResourceNotFoundException("Utilisateur introuvable dans MS1.");
        }
        if (status == 403) {
            String responseBody = safeResponseBody(ex);
            if (responseBody.contains(MS1_PROFILE_MISSING_HINT)) {
                return new ResourceNotFoundException("Utilisateur introuvable dans MS1.");
            }
            return new ForbiddenException("Acces refuse par MS1 : autorisations insuffisantes.");
        }
        return new ServiceUnavailableException(
                "Le service MS1 (User Management) est indisponible. Reessayez plus tard."
        );
    }

    private String safeResponseBody(FeignException ex) {
        try {
            String body = ex.contentUTF8();
            return body != null ? body : "";
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private void validateVerifiedUser(UserRemoteDTO remoteUser) {
        if (remoteUser == null || remoteUser.getId() == null) {
            throw new ResourceNotFoundException("Utilisateur introuvable dans MS1.");
        }

        if (remoteUser.getStatus() == null || !ACTIVE_STATUS.equalsIgnoreCase(remoteUser.getStatus())) {
            throw new UnauthorizedException("Le compte utilisateur n'est pas actif dans MS1.");
        }

        if (!REQUIRED_ROLE.equals(remoteUser.getUserRole())) {
            throw new ForbiddenException(
                    "Acces refuse : le role " + REQUIRED_ROLE + " est requis."
            );
        }
    }

    private UserRemoteDTO getCachedVerifiedUser() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        Object cached = attributes.getAttribute(VERIFIED_USER_ATTR, RequestAttributes.SCOPE_REQUEST);
        return cached instanceof UserRemoteDTO user ? user : null;
    }

    private void cacheVerifiedUserInRequest(UserRemoteDTO user) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            attributes.setAttribute(VERIFIED_USER_ATTR, user, RequestAttributes.SCOPE_REQUEST);
        }
    }
}
