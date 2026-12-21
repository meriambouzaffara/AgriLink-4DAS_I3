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
class ApiGatewayMs4RouteTest {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void deliveryServiceRouteShouldExistAndForwardWithoutRewrite() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();

        Route ms4Route = routes.stream()
                .filter(route -> "delivery-service".equals(route.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Route 'delivery-service' introuvable"));

        assertThat(ms4Route.getUri()).isEqualTo(URI.create("http://localhost:8084"));
        assertThat(ms4Route.getFilters()).isEmpty();

        MockServerWebExchange matchingExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/ms4/deliveries/76b1d0e3-ad40-46e3-b3b9-c78d40a4e155").build()
        );
        Boolean matched = Mono.from(ms4Route.getPredicate().apply(matchingExchange)).block();
        assertThat(matched).isTrue();

        MockServerWebExchange nonMatchingExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/other/deliveries").build()
        );
        Boolean nonMatched = Mono.from(ms4Route.getPredicate().apply(nonMatchingExchange)).block();
        assertThat(nonMatched).isFalse();
    }
}
