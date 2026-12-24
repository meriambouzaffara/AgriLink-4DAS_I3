package com.agrilink.delivery.security;

import com.agrilink.delivery.dto.response.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Configuration de sécurité stateless OAuth2 Resource Server (JWT Keycloak) pour MS4.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthConverter jwtAuthConverter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        // Endpoints techniques publics
                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/error"
                        ).permitAll()
                        // Opérations d'administration MS4
                        .requestMatchers(HttpMethod.POST, "/api/ms4/deliveries").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/ms4/deliveries").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/ms4/deliveries/*/assign").hasRole("ADMIN")
                        // Confirmation de réception client (contrôle fin propriété dans le contrôleur)
                        .requestMatchers(HttpMethod.PATCH, "/api/ms4/deliveries/*/confirm-reception")
                                .hasRole("CLIENT")
                        // Mise à jour de statut (contrôle fin propriété + statuts autorisés dans le contrôleur)
                        .requestMatchers(HttpMethod.PATCH, "/api/ms4/deliveries/*/status")
                                .hasAnyRole("ADMIN", "TRANSPORTEUR")
                        // Modification d'adresse / date prévue (PENDING ou ASSIGNED) : ADMIN uniquement
                        .requestMatchers(HttpMethod.PATCH, "/api/ms4/deliveries/*")
                                .hasRole("ADMIN")
                        // Compteur actif : exception ciblée pour les appels Feign internes MS1 sans JWT
                        // (le contrôle de rôle/propriété reste appliqué si un JWT est fourni ;
                        //  API Gateway :9000 continue d'exiger un JWT pour tout appel externe /api/ms4/**).
                        // À restreindre à hasAnyRole("ADMIN", "TRANSPORTEUR") dès que MS1 propagera le Bearer JWT.
                        .requestMatchers(HttpMethod.GET, "/api/ms4/deliveries/transporter/*/active-count")
                                .permitAll()
                        // Listing ciblé par client / transporteur (contrôle fin UUID dans le contrôleur)
                        .requestMatchers(HttpMethod.GET, "/api/ms4/deliveries/client/*")
                                .hasAnyRole("ADMIN", "CLIENT")
                        .requestMatchers(HttpMethod.GET, "/api/ms4/deliveries/transporter/*")
                                .hasAnyRole("ADMIN", "TRANSPORTEUR")
                        // Consultation livraison et tracking (contrôle fin de propriété dans le contrôleur)
                        .requestMatchers(HttpMethod.GET, "/api/ms4/deliveries/**")
                                .hasAnyRole("ADMIN", "CLIENT", "TRANSPORTEUR")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter.build()))
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Jeton absent, invalide ou expiré",
                                        request.getRequestURI()
                                ))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeError(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "Accès refusé : autorisations insuffisantes",
                                        request.getRequestURI()
                                )));

        return http.build();
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String message,
            String path) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiErrorResponse body = new ApiErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                path,
                null
        );
        objectMapper.writeValue(response.getWriter(), body);
    }
}
