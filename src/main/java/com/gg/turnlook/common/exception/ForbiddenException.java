package com.gg.turnlook.common.exception;



/**
 * Excepción de acceso prohibido que se traduce a HTTP 403.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
