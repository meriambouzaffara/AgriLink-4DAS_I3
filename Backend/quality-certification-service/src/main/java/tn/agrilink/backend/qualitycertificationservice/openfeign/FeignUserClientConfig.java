package tn.agrilink.backend.qualitycertificationservice.openfeign;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Configuration Feign dediee a UserManagementClient (sans @Configuration global)
 * pour transmettre le header Authorization: Bearer ... vers MS1 sans modifier MS2.
 */
public class FeignUserClientConfig {

    @Bean
    public RequestInterceptor bearerTokenRequestInterceptor() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String authorizationHeader = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorizationHeader != null && !authorizationHeader.isBlank()) {
                    template.header(HttpHeaders.AUTHORIZATION, authorizationHeader.trim());
                }
            }
        };
    }
}
