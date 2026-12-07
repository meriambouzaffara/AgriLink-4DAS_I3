package com.agrilink.usermanagementservice.security;

import com.agrilink.usermanagementservice.exception.ErrorResponse;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${spring.h2.console.enabled:false}")
    private boolean h2ConsoleEnabled;

    @Value("${app.cors.allowed-origins:http://localhost:4200}")
    private List<String> allowedOrigins;

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtAuthConverter converter,
                                    UserStatusCheckFilter userStatusCheckFilter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())   // API stateless : pas de session ni de cookie d'authentification
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> {
                    // Inscription publique (aucun JWT prealable requis)
                    a.requestMatchers(HttpMethod.POST, "/api/ms1/users/register").permitAll();
                    // Documentation de l'API (retirer ou restreindre en production)
                    a.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll();
                    if (h2ConsoleEnabled) {
                        a.requestMatchers("/h2-console/**").permitAll();   // DEV UNIQUEMENT
                    }
                    a.requestMatchers("/error").permitAll();
                    a.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter.build()))
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, 401, "Unauthorized",
                                        "Jeton absent, invalide ou expire", request.getRequestURI()))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, 403, "Forbidden",
                                        "Acces refuse : role insuffisant", request.getRequestURI())))
                // Verifie le statut H2 du profil apres validation du JWT
                .addFilterAfter(userStatusCheckFilter, BearerTokenAuthenticationFilter.class);

        if (h2ConsoleEnabled) {
            http.headers(h -> h.frameOptions(f -> f.sameOrigin()));   // la console H2 utilise des iframes
        }
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * Serialise une reponse d'erreur JSON via ObjectMapper.
     * Utilise comme point d'entree pour les erreurs 401/403 de Spring Security
     * (avant que le filtre servlet ne prenne la main).
     * Ne divulgue pas de secrets ni de stack traces.
     */
    private void writeError(HttpServletResponse response, int status, String error,
                            String message, String path) throws IOException {

        if (response.isCommitted()) {
            return;
        }

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ErrorResponse body = new ErrorResponse(
                LocalDateTime.now(),
                status,
                error,
                message,
                path
        );

        objectMapper.writeValue(response.getWriter(), body);
    }
}
