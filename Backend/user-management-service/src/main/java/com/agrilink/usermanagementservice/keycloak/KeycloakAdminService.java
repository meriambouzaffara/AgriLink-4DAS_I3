
package com.agrilink.usermanagementservice.keycloak;

import com.agrilink.usermanagementservice.exception.KeycloakException;
import com.agrilink.usermanagementservice.exception.ProfileAlreadyExistsException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class KeycloakAdminService {

    private static final Logger log = LoggerFactory.getLogger(KeycloakAdminService.class);

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    /**
     * Marge de securite appliquee avant l'expiration declaree du token (en secondes).
     * Garantit que le token reste valide pendant le traitement de la requete courante.
     */
    private static final long TOKEN_EXPIRY_MARGIN_SECONDS = 30L;

    /**
     * Duree minimale acceptable pour expires_in.
     * Un token qui expire dans moins de 60 secondes n'est pas mis en cache.
     */
    private static final long MIN_EXPIRES_IN_SECONDS = 60L;

    private final KeycloakProperties properties;
    private final RestClient restClient;

    // Champs du cache : volatile pour la visibilite entre threads.
    private volatile String cachedToken;
    private volatile Instant tokenExpiresAt;
    // Verrou d'ecriture pour le double-checked locking.
    private final Object tokenLock = new Object();

    public KeycloakAdminService(
            KeycloakProperties properties,
            RestClient.Builder builder
    ) {
        this.properties = properties;
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .build();
    }

    // ==========================================
    // TOKEN D'ADMINISTRATION
    // ==========================================

    /**
     * Retourne un token d'administration Keycloak valide.
     *
     * <p>Le token est mis en cache et reutilise tant qu'il reste valide
     * avec la marge de securite configuree. Si le champ {@code expires_in}
     * est absent, nul ou inferieur a {@value MIN_EXPIRES_IN_SECONDS} secondes,
     * le token n'est PAS mis en cache afin d'eviter d'utiliser un token
     * potentiellement expire.</p>
     *
     * <p>Thread-safe via double-checked locking.</p>
     */
    private String getAdminToken() {

        // Verification rapide sans verrou
        if (isCachedTokenValid()) {
            return cachedToken;
        }

        synchronized (tokenLock) {
            // Deuxieme verification dans la section synchronisee
            if (isCachedTokenValid()) {
                return cachedToken;
            }
            return fetchAndCacheToken();
        }
    }

    /**
     * Invalide le cache et obtient un nouveau token.
     * Appele apres un 401 retourne par l'API d'administration de Keycloak.
     */
    private String forceRefreshToken() {
        synchronized (tokenLock) {
            invalidateCache();
            return fetchAndCacheToken();
        }
    }

    private boolean isCachedTokenValid() {
        return cachedToken != null
                && tokenExpiresAt != null
                && Instant.now().isBefore(tokenExpiresAt.minusSeconds(TOKEN_EXPIRY_MARGIN_SECONDS));
    }

    private void invalidateCache() {
        cachedToken = null;
        tokenExpiresAt = null;
    }

    /**
     * Effectue l'appel HTTP vers Keycloak pour obtenir un nouveau token.
     * Met le cache a jour uniquement si {@code expires_in} est valide et suffisant.
     * Doit etre appele dans un bloc synchronise sur {@code tokenLock}.
     */
    private String fetchAndCacheToken() {

        if (properties.clientSecret() == null || properties.clientSecret().isBlank()) {
            throw new KeycloakException(
                    "Le secret du client Keycloak n'est pas configure."
            );
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());

        try {
            Map<String, Object> tokenResponse = restClient.post()
                    .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(MAP_TYPE);

            if (tokenResponse == null || tokenResponse.get("access_token") == null) {
                throw new KeycloakException(
                        "Keycloak n'a pas retourne de token d'administration."
                );
            }

            String newToken = String.valueOf(tokenResponse.get("access_token"));

            // Validation de expires_in : doit etre present et suffisamment long.
            Object expiresInRaw = tokenResponse.get("expires_in");

            if (!(expiresInRaw instanceof Number)) {
                // expires_in absent ou type inattendu : ne pas mettre en cache.
                log.warn("KeycloakAdminService : expires_in absent ou invalide ({})."
                        + " Le token ne sera pas mis en cache.", expiresInRaw);
                invalidateCache();
                return newToken;
            }

            long expiresIn = ((Number) expiresInRaw).longValue();

            if (expiresIn < MIN_EXPIRES_IN_SECONDS) {
                // Token trop court ou valeur incoherente : ne pas mettre en cache.
                log.warn("KeycloakAdminService : expires_in={} est inferieur au minimum requis ({})."
                        + " Le token ne sera pas mis en cache.", expiresIn, MIN_EXPIRES_IN_SECONDS);
                invalidateCache();
                return newToken;
            }

            // Token valide : mise en cache.
            cachedToken = newToken;
            tokenExpiresAt = Instant.now().plusSeconds(expiresIn);
            return cachedToken;

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Impossible d'obtenir un token d'administration Keycloak.",
                    e
            );
        }
    }

    // ==========================================
    // CREATION D'UN UTILISATEUR
    // ==========================================

    /**
     * Cree un utilisateur dans Keycloak et retourne son identifiant (keycloakId).
     *
     * <p>Si la creation reussit mais que le header {@code Location} est absent
     * ou malformed, la methode tente de supprimer le compte cree (par username)
     * pour eviter un compte orphelin, puis leve une {@link KeycloakException}.</p>
     *
     * @return l'identifiant Keycloak (UUID) de l'utilisateur cree.
     * @throws KeycloakException si la creation echoue ou si l'ID ne peut pas etre recupere.
     */
    public String createUser(
            String username,
            String email,
            String firstName,
            String lastName,
            String password
    ) {
        Map<String, Object> body = Map.of(
                "username", username,
                "email", email,
                "firstName", firstName,
                "lastName", lastName,
                "enabled", true,
                "emailVerified", false,
                "credentials", List.of(
                        Map.of(
                                "type", "password",
                                "value", password,
                                "temporary", false
                        )
                )
        );

        String token = getAdminToken();

        try {
            ResponseEntity<Void> response = restClient.post()
                    .uri("/admin/realms/{realm}/users", properties.realm())
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            return extractUserIdFromLocation(response, username);

        } catch (HttpClientErrorException.Unauthorized e) {
            // Token expire cote serveur Keycloak : rafraichir et reessayer une seule fois.
            String refreshedToken = forceRefreshToken();
            try {
                ResponseEntity<Void> response = restClient.post()
                        .uri("/admin/realms/{realm}/users", properties.realm())
                        .headers(headers -> headers.setBearerAuth(refreshedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .toBodilessEntity();

                return extractUserIdFromLocation(response, username);

            } catch (HttpClientErrorException.Conflict ce) {
                throw new ProfileAlreadyExistsException(
                        "Un compte avec ce username ou cet email existe deja."
                );
            } catch (RestClientException re) {
                throw new KeycloakException(
                        "Erreur lors de la creation du compte Keycloak (apres rafraichissement du token).", re
                );
            }

        } catch (HttpClientErrorException.Conflict e) {
            throw new ProfileAlreadyExistsException(
                    "Un compte avec ce username ou cet email existe deja."
            );

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Erreur lors de la creation du compte Keycloak.", e
            );
        }
    }

    /**
     * Extrait l'identifiant utilisateur depuis le header Location de la reponse Keycloak.
     *
     * <p>Si le header est absent ou malformed, tente de supprimer le compte
     * cree par username pour eviter un compte orphelin, puis leve une exception.</p>
     */
    private String extractUserIdFromLocation(ResponseEntity<Void> response, String username) {

        URI location = response.getHeaders().getLocation();

        if (location == null || location.getPath() == null || location.getPath().isBlank()) {
            // Compte cree mais ID inaccessible : tentative de nettoyage par username.
            tryDeleteUserByUsername(username);
            throw new KeycloakException(
                    "Le compte a ete cree dans Keycloak, mais son identifiant est introuvable "
                            + "dans le header Location. Une suppression a ete tentee pour eviter un orphelin."
            );
        }

        String path = location.getPath();
        String userId = path.substring(path.lastIndexOf('/') + 1);

        if (userId.isBlank()) {
            tryDeleteUserByUsername(username);
            throw new KeycloakException(
                    "L'identifiant Keycloak extrait du header Location est vide. "
                            + "Une suppression a ete tentee pour eviter un orphelin."
            );
        }

        return userId;
    }

    /**
     * Tente de retrouver et supprimer un utilisateur Keycloak par son username.
     * Utilise uniquement pour le nettoyage d'urgence apres une perte du header Location.
     * Les exceptions sont uniquement loguees (best-effort).
     */
    private void tryDeleteUserByUsername(String username) {
        try {
            String token = getAdminToken();

            // Recherche par username exact dans Keycloak
            List<Map<String, Object>> users = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/admin/realms/{realm}/users")
                            .queryParam("username", username)
                            .queryParam("exact", "true")
                            .build(properties.realm()))
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {});

            if (users != null && !users.isEmpty()) {
                Object id = users.get(0).get("id");
                if (id != null) {
                    deleteUser(String.valueOf(id));
                }
            }
        } catch (RuntimeException cleanupEx) {
            log.error("KeycloakAdminService : echec du nettoyage d'urgence du compte username='{}'. "
                    + "Un compte orphelin peut exister dans Keycloak.", username, cleanupEx);
        }
    }

    // ==========================================
    // ATTRIBUTION D'UN ROLE REALM
    // ==========================================

    /**
     * Attribue un role Realm existant a un utilisateur Keycloak.
     */
    public void assignRealmRole(String userId, String roleName) {

        String token = getAdminToken();

        try {
            Map<String, Object> role = fetchRealmRole(token, roleName);

            restClient.post()
                    .uri(
                            "/admin/realms/{realm}/users/{userId}/role-mappings/realm",
                            properties.realm(),
                            userId
                    )
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role))
                    .retrieve()
                    .toBodilessEntity();

        } catch (HttpClientErrorException.Unauthorized e) {
            String refreshedToken = forceRefreshToken();
            try {
                Map<String, Object> role = fetchRealmRole(refreshedToken, roleName);
                restClient.post()
                        .uri(
                                "/admin/realms/{realm}/users/{userId}/role-mappings/realm",
                                properties.realm(),
                                userId
                        )
                        .headers(headers -> headers.setBearerAuth(refreshedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(List.of(role))
                        .retrieve()
                        .toBodilessEntity();

            } catch (HttpClientErrorException.NotFound nfe) {
                throw new KeycloakException(
                        "Utilisateur ou role introuvable dans Keycloak.", nfe
                );
            } catch (RestClientException re) {
                throw new KeycloakException(
                        "Impossible d'attribuer le role " + roleName + " (apres rafraichissement du token).", re
                );
            }

        } catch (HttpClientErrorException.NotFound e) {
            throw new KeycloakException(
                    "Utilisateur ou role introuvable dans Keycloak.", e
            );

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Impossible d'attribuer le role " + roleName + ".", e
            );
        }
    }

    private Map<String, Object> fetchRealmRole(String token, String roleName) {
        Map<String, Object> role = restClient.get()
                .uri(
                        "/admin/realms/{realm}/roles/{roleName}",
                        properties.realm(),
                        roleName
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(MAP_TYPE);

        if (role == null || role.get("id") == null) {
            throw new KeycloakException(
                    "Le role " + roleName + " n'existe pas dans Keycloak."
            );
        }

        return role;
    }

    // ==========================================
    // SUPPRESSION D'UN UTILISATEUR
    // ==========================================

    /**
     * Supprime un utilisateur de Keycloak.
     * Si l'utilisateur n'existe pas, l'operation est consideree comme reussie.
     */
    public void deleteUser(String userId) {

        String token = getAdminToken();

        try {
            restClient.delete()
                    .uri(
                            "/admin/realms/{realm}/users/{userId}",
                            properties.realm(),
                            userId
                    )
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .toBodilessEntity();

        } catch (HttpClientErrorException.Unauthorized e) {
            String refreshedToken = forceRefreshToken();
            try {
                restClient.delete()
                        .uri(
                                "/admin/realms/{realm}/users/{userId}",
                                properties.realm(),
                                userId
                        )
                        .headers(headers -> headers.setBearerAuth(refreshedToken))
                        .retrieve()
                        .toBodilessEntity();

            } catch (HttpClientErrorException.NotFound nfe) {
                // Deja supprime : acceptable.
            } catch (RestClientException re) {
                throw new KeycloakException(
                        "Impossible de supprimer le compte Keycloak (apres rafraichissement du token).", re
                );
            }

        } catch (HttpClientErrorException.NotFound e) {
            // L'utilisateur n'existe deja plus : aucune action necessaire.

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Impossible de supprimer le compte Keycloak.", e
            );
        }
    }

    // ==========================================
    // ACTIVATION / DESACTIVATION D'UN UTILISATEUR
    // ==========================================

    /**
     * Active ou desactive un compte utilisateur dans Keycloak.
     *
     * <p>Envoie uniquement le champ {@code enabled} dans le corps de la requete.
     * L'API Admin Keycloak fusionne les attributs : les autres champs du profil
     * (email, firstName, etc.) ne sont pas ecrases.</p>
     *
     * @param userId  Identifiant Keycloak de l'utilisateur.
     * @param enabled {@code true} pour activer, {@code false} pour desactiver.
     * @throws KeycloakException si l'utilisateur est introuvable ou si Keycloak est inaccessible.
     */
    public void setUserEnabled(String userId, boolean enabled) {

        // Envoyer uniquement le champ a mettre a jour.
        // L'API Admin Keycloak (PUT /admin/realms/{realm}/users/{id}) accepte
        // une representation partielle et fusionne les champs non fournis.
        Map<String, Object> body = Map.of("enabled", enabled);

        String token = getAdminToken();

        try {
            executeSetUserEnabled(token, userId, body);

        } catch (HttpClientErrorException.Unauthorized e) {
            // Token expire : rafraichir et reessayer une seule fois.
            String refreshedToken = forceRefreshToken();
            try {
                executeSetUserEnabled(refreshedToken, userId, body);

            } catch (HttpClientErrorException.NotFound nfe) {
                throw new KeycloakException(
                        "Utilisateur introuvable dans Keycloak (id=" + userId + ").", nfe
                );
            } catch (RestClientException re) {
                throw new KeycloakException(
                        "Impossible de mettre a jour le statut du compte Keycloak "
                                + "(apres rafraichissement du token).", re
                );
            }

        } catch (HttpClientErrorException.NotFound e) {
            throw new KeycloakException(
                    "Utilisateur introuvable dans Keycloak (id=" + userId + ").", e
            );

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Impossible de mettre a jour le statut du compte Keycloak.", e
            );
        }
    }

    private void executeSetUserEnabled(String token, String userId, Map<String, Object> body) {
        restClient.put()
                .uri(
                        "/admin/realms/{realm}/users/{userId}",
                        properties.realm(),
                        userId
                )
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    // ==========================================
    // MISE A JOUR DU PROFIL UTILISATEUR
    // ==========================================

    /**
     * Met a jour les informations personnelles d'un utilisateur dans Keycloak
     * (prenom, nom, telephone, adresse) en utilisant son keycloakId.
     *
     * <p>Lit d'abord la representation existante (GET) puis fusionne uniquement
     * {@code firstName}, {@code lastName} et les attributs {@code phone} / {@code address}
     * sans modifier le role, l'identifiant, le statut {@code enabled}, le username ou l'email.</p>
     *
     * @throws KeycloakException si l'utilisateur est introuvable ou si Keycloak echoue.
     */
    public void updateUserProfile(
            String userId,
            String firstName,
            String lastName,
            String phone,
            String address
    ) {
        String token = getAdminToken();

        try {
            executeUpdateUserProfile(token, userId, firstName, lastName, phone, address);

        } catch (HttpClientErrorException.Unauthorized e) {
            // Token expire : rafraichir et reessayer une seule fois.
            String refreshedToken = forceRefreshToken();
            try {
                executeUpdateUserProfile(refreshedToken, userId, firstName, lastName, phone, address);

            } catch (HttpClientErrorException.NotFound nfe) {
                throw new KeycloakException(
                        "Utilisateur introuvable dans Keycloak (id=" + userId + ").", nfe
                );
            } catch (RestClientException re) {
                throw new KeycloakException(
                        "Impossible de mettre a jour le profil dans Keycloak "
                                + "(apres rafraichissement du token).", re
                );
            }

        } catch (HttpClientErrorException.NotFound e) {
            throw new KeycloakException(
                    "Utilisateur introuvable dans Keycloak (id=" + userId + ").", e
            );

        } catch (RestClientException e) {
            throw new KeycloakException(
                    "Impossible de mettre a jour le profil dans Keycloak.", e
            );
        }
    }

    private void executeUpdateUserProfile(
            String token,
            String userId,
            String firstName,
            String lastName,
            String phone,
            String address
    ) {
        Map<String, Object> existingUser = restClient.get()
                .uri(
                        "/admin/realms/{realm}/users/{userId}",
                        properties.realm(),
                        userId
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(MAP_TYPE);

        if (existingUser == null) {
            throw new KeycloakException(
                    "Utilisateur introuvable dans Keycloak (id=" + userId + ")."
            );
        }

        // Copier la representation existante pour ne pas ecraser les autres champs
        // (username, email, enabled, autres attributs).
        Map<String, Object> updatedUser = new LinkedHashMap<>(existingUser);
        updatedUser.put("firstName", firstName);
        updatedUser.put("lastName", lastName);

        Map<String, Object> updatedAttributes = new LinkedHashMap<>();
        Object rawAttributes = existingUser.get("attributes");
        if (rawAttributes instanceof Map<?, ?> existingAttributes) {
            existingAttributes.forEach((k, v) -> {
                if (k != null && v != null) {
                    updatedAttributes.put(String.valueOf(k), v);
                }
            });
        }

        updateAttribute(updatedAttributes, "phone", phone);
        updateAttribute(updatedAttributes, "address", address);
        updatedUser.put("attributes", updatedAttributes);

        restClient.put()
                .uri(
                        "/admin/realms/{realm}/users/{userId}",
                        properties.realm(),
                        userId
                )
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(updatedUser)
                .retrieve()
                .toBodilessEntity();
    }

    private void updateAttribute(Map<String, Object> attributes, String key, String value) {
        if (value == null || value.isBlank()) {
            attributes.remove(key);
        } else {
            attributes.put(key, List.of(value.trim()));
        }
    }
}
