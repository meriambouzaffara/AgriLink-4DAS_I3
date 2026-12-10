package com.agrilink.order.identity;

import com.agrilink.order.client.UserMS1ResponseDTO;
import com.agrilink.order.client.UserManagementClient;
import com.agrilink.order.exception.IdentityServiceUnavailableException;
import com.agrilink.order.exception.UnauthorizedException;
import feign.FeignException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.regex.Pattern;

@Component
@Profile("integration")
public class FeignCustomerIdentityResolver implements CustomerIdentityResolver {
    private static final Pattern BEARER = Pattern.compile("Bearer [A-Za-z0-9._~+/-]+={0,2}", Pattern.CASE_INSENSITIVE);

    private final UserManagementClient users;

    public FeignCustomerIdentityResolver(UserManagementClient users) {
        this.users = users;
    }

    @Override
    public Long currentCustomerId(HttpServletRequest request) {
        return currentCustomer(request).id();
    }

    @Override
    public CustomerIdentity currentCustomer(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !BEARER.matcher(authorization).matches()) {
            throw new UnauthorizedException("A valid Bearer authorization header is required");
        }

        UserMS1ResponseDTO profile;
        try {
            profile = users.getConnectedUser(authorization);
        } catch (FeignException exception) {
            if (exception.status() == 401 || exception.status() == 403 || exception.status() == 404) {
                throw new UnauthorizedException("MS1 rejected the customer credentials");
            }
            throw new IdentityServiceUnavailableException("Customer identity service is unavailable", exception);
        }

        if (profile == null || profile.id() == null || profile.id() <= 0
                || !"CLIENT".equals(profile.userRole()) || !"ACTIVE".equals(profile.status())) {
            throw new UnauthorizedException("An active customer profile is required");
        }
        return new CustomerIdentity(profile.id(), profile.address(), parseKeycloakId(profile.keycloakId()));
    }

    private UUID parseKeycloakId(String keycloakId) {
        if (keycloakId == null || keycloakId.isBlank()) return null;
        try {
            UUID parsed = UUID.fromString(keycloakId);
            return parsed.toString().equalsIgnoreCase(keycloakId) ? parsed : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
