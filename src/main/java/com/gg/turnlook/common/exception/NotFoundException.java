package com.gg.turnlook.common.exception;



/**
 * Excepción de recurso no encontrado que se traduce a HTTP 404.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
