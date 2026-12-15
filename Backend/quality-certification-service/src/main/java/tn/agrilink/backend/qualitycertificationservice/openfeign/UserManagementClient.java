package tn.agrilink.backend.qualitycertificationservice.openfeign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import tn.agrilink.backend.qualitycertificationservice.dto.UserRemoteDTO;

/**
 * Client OpenFeign pour la communication synchrone avec MS1 (user-management-service)
 * via la decouverte de services Eureka.
 */
@FeignClient(
        name = "user-management-service",
        configuration = FeignUserClientConfig.class
)
public interface UserManagementClient {

    @GetMapping("/api/ms1/users/me")
    UserRemoteDTO getCurrentUser();
}
