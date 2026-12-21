package tn.agrilink.backend.qualitycertificationservice.configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

    @Configuration
    public class SecurityConfig {

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(csrf -> csrf.disable())

                    .headers(headers -> headers
                            .frameOptions(frame -> frame.sameOrigin())
                    )

                    .authorizeHttpRequests(authorize -> authorize

                            // Autoriser uniquement la console H2
                            .requestMatchers("/h2", "/h2/**").permitAll()

                            // Swagger et Health
                            .requestMatchers(
                                    "/actuator/health",
                                    "/v3/api-docs/**",
                                    "/swagger-ui/**",
                                    "/swagger-ui.html"
                            ).permitAll()

                            // Les autres API nécessitent un JWT valide
                            .anyRequest().authenticated()
                    )

                    .oauth2ResourceServer(oauth ->
                            oauth.jwt(Customizer.withDefaults())
                    )

                    .build();
        }
    }
