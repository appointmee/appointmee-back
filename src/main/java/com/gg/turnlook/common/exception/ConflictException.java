package com.gg.turnlook.common.exception;



/**
 * Excepción de conflicto de estado o negocio que se traduce a HTTP 409.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
