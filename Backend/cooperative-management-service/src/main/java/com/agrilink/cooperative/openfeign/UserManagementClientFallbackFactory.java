package com.agrilink.cooperative.openfeign;

import com.agrilink.cooperative.exception.RemoteServiceUnavailableException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class UserManagementClientFallbackFactory implements FallbackFactory<UserManagementClient> {

    @Override
    public UserManagementClient create(Throwable cause) {
        return () -> {
            throw translate(cause);
        };
    }

    private RuntimeException translate(Throwable cause) {
        if (cause instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new RemoteServiceUnavailableException("MS1 est indisponible.", cause);
    }
}
