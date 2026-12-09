package com.agrilink.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "user-management-service")
public interface UserManagementClient {
    @GetMapping("/api/ms1/users/me")
    UserMS1ResponseDTO getConnectedUser(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader);
}
