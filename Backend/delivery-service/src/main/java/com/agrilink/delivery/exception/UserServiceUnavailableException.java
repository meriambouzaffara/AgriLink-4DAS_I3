package com.agrilink.delivery.exception;

/**
 * Levée lorsque MS1 (user-management-service) est indisponible ou en timeout lors de la validation d'un transporteur.
 */
public class UserServiceUnavailableException extends RuntimeException {

    public UserServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public UserServiceUnavailableException(String message) {
        super(message);
    }
}
