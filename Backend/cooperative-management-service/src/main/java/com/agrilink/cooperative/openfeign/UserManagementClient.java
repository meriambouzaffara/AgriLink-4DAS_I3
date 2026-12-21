package com.agrilink.cooperative.openfeign;

import com.agrilink.cooperative.dto.external.UserRemoteDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(
        name = "user-management-service",
        configuration = {FeignUserClientConfig.class, FeignRetryConfig.class},
        fallbackFactory = UserManagementClientFallbackFactory.class
)
public interface UserManagementClient {

    @GetMapping("/api/ms1/users/me")
    UserRemoteDto getCurrentUser();
}
