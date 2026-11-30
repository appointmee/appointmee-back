package com.gg.turnlook.common.exception;



/**
 * Excepción de solicitud inválida que se traduce a HTTP 400.
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
