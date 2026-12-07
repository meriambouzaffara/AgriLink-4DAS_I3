package com.agrilink.delivery.exception;

/**
 * Exception levée lorsqu'une opération métier est incompatible avec l'état actuel de la livraison.
 */
public class InvalidDeliveryOperationException extends RuntimeException {

    public InvalidDeliveryOperationException(String message) {
        super(message);
    }
}
