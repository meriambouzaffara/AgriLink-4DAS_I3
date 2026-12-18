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
class ApiGatewayMs5RouteTest {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void cooperativeServiceRouteShouldUseEurekaAndPreserveMs5Path() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();

        Route ms5Route = routes.stream()
                .filter(route -> "cooperative-management-service".equals(route.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Route 'cooperative-management-service' introuvable"));

        assertThat(ms5Route.getUri()).isEqualTo(URI.create("lb://cooperative-management-service"));
        assertThat(ms5Route.getFilters()).isEmpty();

        MockServerWebExchange matchingExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/ms5/besoins").build()
        );
        Boolean matched = Mono.from(ms5Route.getPredicate().apply(matchingExchange)).block();
        assertThat(matched).isTrue();
    }
}
