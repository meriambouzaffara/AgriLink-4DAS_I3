package com.agrilink.delivery.exception;

/**
 * Levée lorsqu'une demande de mise à jour d'informations de livraison (adresse/date prévue) est invalide.
 */
public class InvalidDeliveryUpdateException extends RuntimeException {

    public InvalidDeliveryUpdateException(String message) {
        super(message);
    }
}
