package com.agrilink.order.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.List;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI orderOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AgriLink — MS3 Gestion des commandes")
                        .version("1.0.0")
                        .description("MS3 crée et consulte les commandes des clients, confirme et annule les commandes, "
                                + "réserve le stock et suit les statuts de livraison. En intégration, "
                                + "l'identité du client est vérifiée auprès de MS1 avec un JWT Bearer."))
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Jeton JWT d'un client actif, vérifié par MS1 en profil integration.")))
                .tags(List.of(new Tag().name("Commandes").description("Création, consultation et historique des commandes."),
                        new Tag().name("Cycle de vie").description("Confirmation et annulation des commandes.")));
    }

    @Bean
    @Profile("dev-mock & !integration")
    public OpenApiCustomizer developmentAuthentication() {
        return openApi -> {
            openApi.getComponents().addSecuritySchemes("devCustomerId", new SecurityScheme()
                    .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                    .name("X-Customer-Id")
                    .description("Identifiant client simulé, disponible uniquement avec dev-mock sans integration."));
            openApi.getPaths().forEach((path, item) -> {
                if (path.equals("/api/orders") || path.startsWith("/api/orders/")) {
                    item.readOperations().forEach(operation -> operation.setSecurity(
                            List.of(new SecurityRequirement().addList("devCustomerId"))));
                }
            });
        };
    }
}
