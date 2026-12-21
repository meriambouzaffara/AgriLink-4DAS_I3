package com.agrilink.delivery.exception;

/**
 * Exception levée lors d'une transition de statut non autorisée ou de données de statut invalides.
 */
public class InvalidDeliveryStatusException extends RuntimeException {

    public InvalidDeliveryStatusException(String message) {
        super(message);
    }
}
