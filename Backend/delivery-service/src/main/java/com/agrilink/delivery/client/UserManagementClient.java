package com.agrilink.delivery.client;

import com.agrilink.delivery.dto.external.UserSummaryResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign vers MS1 (user-management-service) via Eureka
 * pour valider l'existence, le statut actif et le rôle TRANSPORTEUR avant affectation.
 */
@FeignClient(
        name = "user-management-service",
        configuration = FeignUserClientConfig.class
)
public interface UserManagementClient {

    @GetMapping("/api/ms1/users/keycloak/{keycloakId}")
    UserSummaryResponse getUserSummaryByKeycloakId(@PathVariable("keycloakId") String keycloakId);
}
