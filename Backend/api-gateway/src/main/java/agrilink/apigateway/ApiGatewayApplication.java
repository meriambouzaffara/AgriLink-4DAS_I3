package agrilink.apigateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

@SpringBootApplication
@EnableDiscoveryClient
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:4200"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }
    @Bean
    public RouteLocator gatewayRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("agricultural-management-service", r -> r.path("/api/ms2/**")
                        .uri("http://localhost:8082"))
                .route("Customer-relations-service", r -> r.path("/api/ms7/**")
                        .uri("http://localhost:3007"))
                .route("user-management-service", r -> r.path("/api/ms1/**")
                        .uri("http://localhost:8083"))
                //microservice6
                .route("quality-certification-service", r -> r
                        .path("/api/qualite-agricole/**")
                        .uri("http://localhost:8086"))
                .route("cooperative-management-service", r -> r.path("/api/ms5/**")
                        .uri("http://localhost:8085"))
                .route("delivery-service", r -> r.path("/api/ms4/**")
                        .uri("http://localhost:8084"))
                .build();
    }

}
