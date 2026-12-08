package com.agrilink.cooperative.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cooperativeOpenApi(@Value("${server.port:8085}") String port) {
        return new OpenAPI()
                .info(new Info()
                        .title("Cooperative Management Microservice API")
                        .version("1.0.0")
                        .description("REST API to manage client needs (besoins clients), collection announcements " +
                                "(annonces de collecte), and harvest propositions (propositions de recolte).")
                        .contact(new Contact().name("AgriLink MS5")))
                .servers(List.of(new Server().url("http://localhost:" + port).description("Local")));
    }
}
