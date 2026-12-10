package com.agrilink.delivery.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration OpenAPI / Swagger UI pour le microservice MS4 - Delivery Management.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI deliveryOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("AgriLink - MS4 Delivery Service API")
                        .description("API REST de gestion et de suivi des livraisons")
                        .version("1.0.0"));
    }
}
