package com.agrilink.order.client;

/** Fields needed from MS1's UserResponse for customer identity validation. */
public record UserMS1ResponseDTO(Long id, String userRole, String status) {
}
