package agrilink.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ApiGatewayMs3RouteTest {
    @Autowired RouteLocator routeLocator;

    @Test
    void orderRouteUsesDiscoveryAndKeepsTheOriginalPath() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();
        Route route = routes.stream()
                .filter(candidate -> "order-service".equals(candidate.getId()))
                .findFirst().orElseThrow();
        assertThat(route.getUri()).isEqualTo(URI.create("lb://order-service"));
        assertThat(route.getFilters()).isEmpty();
        for (String path : List.of("/api/orders", "/api/orders/42", "/api/orders/customer/12")) {
            Boolean matched = Mono.from(route.getPredicate().apply(MockServerWebExchange.from(
                    MockServerHttpRequest.get(path).build()))).block();
            assertThat(matched).isTrue();
        }
        Boolean unrelated = Mono.from(route.getPredicate().apply(MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/ms7/complaints").build()))).block();
        assertThat(unrelated).isFalse();
    }
}
