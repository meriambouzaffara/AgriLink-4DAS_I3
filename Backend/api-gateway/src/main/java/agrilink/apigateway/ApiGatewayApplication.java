package agrilink.apigateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;


import java.util.List;

@SpringBootApplication
@EnableDiscoveryClient
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }

    
    @Bean
    public RouteLocator gatewayRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("agricultural-management-service", r -> r.path("/api/ms2/**")
                        .filters(f -> f.filter(new Ms2IdentityFilter()))
                        .uri("lb://agricultural-management-service"))
                .route("Customer-relations-service", r -> r.path("/api/ms7/**")
                        .uri("lb://customer-relations-service"))
                .route("user-management-service", r -> r.path("/api/ms1/**")
                        .uri("lb://user-management-service"))
                .route("order-service", r -> r.path("/api/orders", "/api/orders/**")
                        .uri("lb://order-service"))
                //microservice6
                .route("quality-certification-service", r -> r
                        .path("/api/qualite-agricole/**")
                        .uri("http://localhost:8086"))
                .route("cooperative-management-service", r -> r.path("/api/ms5/**")
                        .uri("lb://cooperative-management-service"))
                .route("delivery-service", r -> r.path("/api/ms4/**")
                        .uri("http://localhost:8084"))
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of("http://localhost:4200"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

}
