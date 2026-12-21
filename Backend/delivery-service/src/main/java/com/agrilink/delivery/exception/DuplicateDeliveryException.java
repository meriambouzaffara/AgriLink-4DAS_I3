package com.agrilink.delivery.exception;

/**
 * Exception levée lorsqu'une livraison existe déjà pour une commande donnée (idempotence orderId).
 */
public class DuplicateDeliveryException extends RuntimeException {

    public DuplicateDeliveryException(String message) {
        super(message);
    }
}
