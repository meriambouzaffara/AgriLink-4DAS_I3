package com.agrilink.usermanagementservice.exception;

/**
 * Exception levee lorsqu'un transporteur possede encore des livraisons actives
 * et ne peut pas etre desactive (HTTP 409 Conflict).
 */
public class ActiveDeliveriesConflictException extends RuntimeException {

    public ActiveDeliveriesConflictException(String message) {
        super(message);
    }
}
