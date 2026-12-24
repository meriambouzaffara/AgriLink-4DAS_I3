package com.agrilink.delivery.dto.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Miroir exact du DTO {@code UserSummaryResponse} retourné par MS1
 * sur {@code GET /api/ms1/users/keycloak/{keycloakId}}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummaryResponse(
        String keycloakId,
        String firstName,
        String lastName,
        String phone,
        String address,
        String userRole,
        String status
) {
}
