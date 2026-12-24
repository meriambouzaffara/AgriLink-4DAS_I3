package com.agrilink.delivery.client;

import feign.Request;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

/**
 * Configuration OpenFeign pour MS4 -> MS1 (convention identique à MS5/MS6) :
 * propage le jeton {@code Authorization: Bearer ...} de l'appelant ADMIN et borne les timeouts.
 */
public class FeignUserClientConfig {

    @Bean
    public RequestInterceptor bearerTokenRequestInterceptor() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorization != null && !authorization.isBlank()) {
                    template.header(HttpHeaders.AUTHORIZATION, authorization.trim());
                }
            }
        };
    }

    @Bean
    public Request.Options feignRequestOptions() {
        return new Request.Options(3, TimeUnit.SECONDS, 5, TimeUnit.SECONDS, true);
    }
}
