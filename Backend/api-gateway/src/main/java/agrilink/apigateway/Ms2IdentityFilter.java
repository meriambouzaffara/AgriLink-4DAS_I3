package agrilink.apigateway;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class Ms2IdentityFilter implements GatewayFilter {
    private static final Set<String> ROLES = Set.of("AGRICULTEUR", "CLIENT", "ADMIN",
            "TRANSPORTEUR", "RESPONSABLE_COOPERATIVE", "RESPONSABLE_QUALITE");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .ofType(JwtAuthenticationToken.class)
                .filter(JwtAuthenticationToken::isAuthenticated)
                .singleOptional()
                .flatMap(auth -> chain.filter(withIdentity(exchange, auth.orElse(null))));
    }

    private ServerWebExchange withIdentity(ServerWebExchange exchange, JwtAuthenticationToken auth) {
        return exchange.mutate().request(request -> request.headers(headers -> {
            headers.remove("X-User-Id");
            headers.remove("X-User-Role");
            headers.remove("X-Utilisateur-Id");
            headers.remove("X-Utilisateur-Role");
            if (auth != null) {
                addVerifiedIdentity(headers, auth);
            }
        })).build();
    }

    private void addVerifiedIdentity(HttpHeaders headers, JwtAuthenticationToken auth) {
        String subject = auth.getToken().getSubject();
        if (subject == null) return;
        try {
            if (!UUID.fromString(subject).toString().equalsIgnoreCase(subject)) return;
        } catch (IllegalArgumentException invalidSubject) {
            return;
        }
        Object access = auth.getToken().getClaims().get("realm_access");
        if (!(access instanceof Map<?, ?> realm) || !(realm.get("roles") instanceof Collection<?> roles)) return;

        roles.stream().filter(String.class::isInstance).map(String.class::cast)
                .map(role -> role.toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", ""))
                .filter(ROLES::contains).findFirst().ifPresent(role -> {
                    headers.set("X-User-Id", subject);
                    headers.set("X-User-Role", role);
                });
    }
}
