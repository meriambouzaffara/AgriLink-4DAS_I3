package com.agrilink.delivery.exception;

/**
 * Exception levée lorsqu'une livraison demandée est introuvable.
 */
public class DeliveryNotFoundException extends RuntimeException {

    public DeliveryNotFoundException(String message) {
        super(message);
    }
}
