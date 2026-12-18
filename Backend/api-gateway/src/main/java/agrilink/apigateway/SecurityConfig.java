package agrilink.apigateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.reactive.CorsConfigurationSource;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity serverHttpSecurity,
            CorsConfigurationSource corsConfigurationSource) {

        return serverHttpSecurity
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))

                .authorizeExchange(exchange -> exchange

                        // Autoriser les requêtes CORS
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Inscription publique MS1
                        .pathMatchers(
                                HttpMethod.POST,
                                "/api/ms1/users/register"
                        ).permitAll()

                        // Consultation publique Marketplace & Catalogue MS2
                        .pathMatchers(
                                HttpMethod.GET,
                                "/api/ms2/marketplace/**",
                                "/api/ms2/products/**"
                        ).permitAll()

                        // Protéger tous les autres endpoints
                        .anyExchange().authenticated()
                )

                // Vérification des JWT Keycloak
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(Customizer.withDefaults())
                )

                .build();
    }
}
