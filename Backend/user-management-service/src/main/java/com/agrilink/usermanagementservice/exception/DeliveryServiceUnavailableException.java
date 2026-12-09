package com.agrilink.usermanagementservice.exception;

/**
 * Exception levee lorsque la communication avec MS4 (delivery-service) echoue
 * (timeout, indisponibilite ou erreur de service : HTTP 503 Service Unavailable).
 */
public class DeliveryServiceUnavailableException extends RuntimeException {

    public DeliveryServiceUnavailableException(String message) {
        super(message);
    }

    public DeliveryServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
