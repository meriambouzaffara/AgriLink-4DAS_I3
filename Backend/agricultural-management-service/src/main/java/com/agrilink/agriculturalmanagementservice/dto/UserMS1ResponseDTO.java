package com.agrilink.agriculturalmanagementservice.dto;

import java.time.LocalDateTime;

public record UserMS1ResponseDTO(
        Long id,
        String keycloakId,
        String firstName,
        String lastName,
        String phone,
        String address,
        String userRole,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
