package agrilink.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.handler.DefaultWebFilterChain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ApiGatewayMs2RouteTest {
    @Autowired RouteLocator routes;
    @Autowired SecurityWebFilterChain security;

    private Route route() {
        return routes.getRoutes().filter(r -> r.getId().equals("agricultural-management-service"))
                .single().block();
    }

    private ServerWebExchange spoofed(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("X-User-Id", "fake").header("X-User-Role", "ADMIN")
                .header("X-Utilisateur-Id", "fake").header("X-Utilisateur-Role", "ADMIN"));
    }

    @Test
    void anonymousCatalogReadsPassSecurityAndRemoveAllIdentityHeaders() {
        Route route = route();
        assertThat(route.getUri().toString()).isEqualTo("lb://agricultural-management-service");
        for (String path : List.of("/api/ms2/products", "/api/ms2/products/" + UUID.randomUUID(),
                "/api/ms2/marketplace/offers")) {
            var exchange = spoofed(path);
            new DefaultWebFilterChain(req -> route.getFilters().get(0).filter(req, forwarded -> {
                var headers = forwarded.getRequest().getHeaders();
                for (String name : List.of("X-User-Id", "X-User-Role", "X-Utilisateur-Id", "X-Utilisateur-Role")) {
                    assertThat(headers.getFirst(name)).isNull();
                }
                forwarded.getResponse().setStatusCode(HttpStatus.OK);
                return forwarded.getResponse().setComplete();
            }), security.getWebFilters().collectList().block()).filter(exchange).block();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void verifiedRealmRoleAndSubjectReplaceSpoofedIdentity() {
        String id = UUID.randomUUID().toString();
        for (String role : List.of("ROLE_AGRICULTEUR", "CLIENT", "ADMIN")) {
            Jwt jwt = Jwt.withTokenValue("test").header("alg", "RS256").subject(id)
                    .claim("realm_access", Map.of("roles", List.of("offline_access", role))).build();
            var exchange = spoofed("/api/ms2/offers").mutate()
                    .principal(reactor.core.publisher.Mono.just(new JwtAuthenticationToken(jwt, List.of()))).build();
            route().getFilters().get(0).filter(exchange, forwarded -> {
                var headers = forwarded.getRequest().getHeaders();
                assertThat(headers.get("X-User-Id")).containsExactly(id);
                assertThat(headers.get("X-User-Role")).containsExactly(role.replace("ROLE_", ""));
                assertThat(headers.getFirst("X-Utilisateur-Id")).isNull();
                assertThat(headers.getFirst("X-Utilisateur-Role")).isNull();
                forwarded.getResponse().setStatusCode(HttpStatus.OK);
                return forwarded.getResponse().setComplete();
            }).block();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.OK);
        }
    }
}
