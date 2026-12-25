package com.agrilink.order.exception;

public class CatalogUnavailableException extends RuntimeException {
    public CatalogUnavailableException(Throwable cause) {
        super("MS2 catalog is unavailable", cause);
    }
}
