
package com.agrilink.usermanagementservice.service;

import com.agrilink.usermanagementservice.dto.request.AdminCreateUserRequest;
import com.agrilink.usermanagementservice.dto.request.CreateProfileRequest;
import com.agrilink.usermanagementservice.dto.request.PublicRegisterRequest;
import com.agrilink.usermanagementservice.dto.request.UpdateProfileRequest;

import com.agrilink.usermanagementservice.dto.response.UserResponse;
import com.agrilink.usermanagementservice.dto.response.UserStatisticsResponse;
import com.agrilink.usermanagementservice.dto.response.UserSummaryResponse;

import com.agrilink.usermanagementservice.enumeration.UserRole;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Set;

public interface UserService {

    // Inscription publique (sans JWT prealable : cree le compte Keycloak puis le profil H2)
    UserResponse register(PublicRegisterRequest request);

    // Inscription personnelle (compte Keycloak deja existant)
    UserResponse createMyProfile(
            String keycloakId,
            Set<String> callerRoles,
            CreateProfileRequest request
    );

    // Consultation et modification du profil personnel
    UserResponse getMyProfile(String keycloakId);

    UserResponse updateMyProfile(
            String keycloakId,
            UpdateProfileRequest request
    );

    // Administration
    UserResponse createManagedUser(AdminCreateUserRequest request);

    UserResponse getById(Long id);

    void deleteUser(Long id, String currentAdminKeycloakId);

    Page<UserResponse> search(
            String name,
            UserRole role,
            Pageable pageable
    );

    UserStatisticsResponse statistics();

    // Activation et desactivation de profil
    UserResponse activateUser(Long id, String currentAdminKeycloakId);

    UserResponse deactivateUser(Long id, String currentAdminKeycloakId);

    // Communication avec les autres microservices
    UserSummaryResponse getSummary(String keycloakId);
}
