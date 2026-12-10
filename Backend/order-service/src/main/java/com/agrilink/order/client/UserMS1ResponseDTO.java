package com.agrilink.order.client;

/** Fields needed from MS1's UserResponse for customer identity validation. */
public record UserMS1ResponseDTO(Long id, String keycloakId, String userRole, String status, String address) {
    public UserMS1ResponseDTO(Long id, String userRole, String status) {
        this(id, null, userRole, status, null);
    }

    public UserMS1ResponseDTO(Long id, String userRole, String status, String address) {
        this(id, null, userRole, status, address);
    }
}
