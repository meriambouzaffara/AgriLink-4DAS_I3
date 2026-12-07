package com.agrilink.usermanagementservice.security;

import com.agrilink.usermanagementservice.enumeration.UserStatus;
import com.agrilink.usermanagementservice.exception.ErrorResponse;
import com.agrilink.usermanagementservice.repository.UserRepository;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Filtre de securite qui verifie, apres validation du JWT par Spring Security,
 * que le profil H2 de l'utilisateur authentifie est ACTIVE.
 *
 * <h3>Regles d'acces :</h3>
 * <ul>
 *   <li>Chemins publics (Swagger, H2 console, /error) : laisser passer sans verification.</li>
 *   <li>POST /api/users (creation de profil) : laisser passer pour permettre la premiere inscription.</li>
 *   <li>Utilisateurs ADMIN : laisser passer sans verification H2
 *       (les ADMIN n'ont pas obligatoirement de profil H2).</li>
 *   <li>JWT valide mais aucun profil H2 : bloquer avec 403 sur tous les endpoints
 *       sauf POST /api/users et les endpoints ADMIN.</li>
 *   <li>Profil H2 INACTIVE : bloquer avec 401.</li>
 *   <li>Profil H2 ACTIVE : laisser passer.</li>
 *   <li>Exception base de donnees : fail-closed avec 503.</li>
 * </ul>
 *
 * <p>L'identite de l'utilisateur est toujours extraite du claim "sub" du JWT
 * (jamais d'un parametre fourni par le client).</p>
 */
@Component
public class UserStatusCheckFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(UserStatusCheckFilter.class);

    /** Chemins completement publics : pas de verification JWT ni de profil. */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/v3/api-docs/**",
            "/h2-console/**",
            "/error"
    );

    /** Endpoint d'inscription publique (aucun JWT ni profil requis). */
    private static final String PUBLIC_REGISTER_PATH = "/api/ms1/users/register";

    /**
     * Endpoint de creation de profil personnel.
     * Autorise pour les utilisateurs authentifies sans profil H2 existant.
     */
    private static final String CREATE_PROFILE_PATH = "/api/ms1/users";

    /** Autorite ADMIN telle qu'elle apparait apres le convertisseur JWT. */
    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public UserStatusCheckFilter(UserRepository userRepository, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if ("POST".equalsIgnoreCase(request.getMethod()) && PUBLIC_REGISTER_PATH.equals(path)) {
            return true;
        }
        return PUBLIC_PATHS.stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        var authentication = SecurityContextHolder.getContext().getAuthentication();

        // Pas de JWT valide : Spring Security gerera l'acces non authentifie.
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            filterChain.doFilter(request, response);
            return;
        }

        // L'identite provient toujours du claim "sub" du JWT, jamais d'un parametre client.
        String keycloakId = jwtAuth.getToken().getSubject();

        if (keycloakId == null || keycloakId.isBlank()) {
            // JWT techniquement valide mais sans "sub" : situation anormale, bloquer.
            writeError(response, request, HttpStatus.UNAUTHORIZED,
                    "Jeton d'authentification invalide : identifiant manquant.");
            return;
        }

        // Les ADMIN n'ont pas necessairement de profil H2 : ils passent sans verification.
        boolean isAdmin = jwtAuth.getAuthorities().stream()
                .anyMatch(a -> ROLE_ADMIN.equals(a.getAuthority()));

        if (isAdmin) {
            filterChain.doFilter(request, response);
            return;
        }

        // POST /api/users (creation de profil) : autorise sans profil H2 existant.
        boolean isProfileCreation = "POST".equalsIgnoreCase(request.getMethod())
                && CREATE_PROFILE_PATH.equals(request.getServletPath());

        if (isProfileCreation) {
            filterChain.doFilter(request, response);
            return;
        }

        // Pour tous les autres endpoints : verifier le profil H2.
        try {
            var userOpt = userRepository.findByKeycloakId(keycloakId);

            if (userOpt.isEmpty()) {
                // Utilisateur authentifie mais sans profil H2 sur un endpoint qui en requiert un.
                writeError(response, request, HttpStatus.FORBIDDEN,
                        "Aucun profil trouve pour ce compte. "
                                + "Veuillez d'abord creer votre profil via POST /api/ms1/users.");
                return;
            }

            if (userOpt.get().getStatus() == UserStatus.INACTIVE) {
                writeError(response, request, HttpStatus.UNAUTHORIZED,
                        "Votre compte est desactive. Contactez un administrateur.");
                return;
            }

            // Profil ACTIVE : continuer normalement.
            filterChain.doFilter(request, response);

        } catch (DataAccessException dbEx) {
            // Echec base de donnees : fail-closed pour ne pas accorder un acces non verifie.
            log.error("UserStatusCheckFilter : echec de la verification du statut H2 "
                    + "pour keycloakId={}. Requete bloquee par securite.", keycloakId, dbEx);
            writeError(response, request, HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service est temporairement indisponible. Veuillez reessayer plus tard.");
        }
    }

    /**
     * Ecrit une reponse d'erreur JSON structuree en utilisant ObjectMapper.
     * Aucune concatenation manuelle de JSON.
     * Ne divulgue pas de secrets, de JWT ni de stack traces.
     */
    private void writeError(
            HttpServletResponse response,
            HttpServletRequest request,
            HttpStatus status,
            String message
    ) throws IOException {

        // Verifier que la reponse n'a pas deja ete committee
        if (response.isCommitted()) {
            return;
        }

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ErrorResponse body = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );

        objectMapper.writeValue(response.getWriter(), body);
    }
}
