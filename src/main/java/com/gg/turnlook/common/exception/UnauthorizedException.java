package com.gg.turnlook.common.exception;



/**
 * Excepción de autenticación/sesión inválida que se traduce a HTTP 401.
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
