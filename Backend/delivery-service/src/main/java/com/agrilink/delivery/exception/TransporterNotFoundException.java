package com.agrilink.delivery.exception;

/**
 * Levée lorsqu'un transporteur référencé par son UUID Keycloak est introuvable dans MS1.
 */
public class TransporterNotFoundException extends RuntimeException {

    public TransporterNotFoundException(String message) {
        super(message);
    }
}
