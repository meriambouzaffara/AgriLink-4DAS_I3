package com.agrilink.cooperative.dto.external;

public record UserRemoteDto(
        Long id,
        String keycloakId,
        String firstName,
        String lastName,
        String phone,
        String address,
        String userRole,
        String status
) {
}
