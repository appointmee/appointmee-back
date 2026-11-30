package com.gg.turnlook.common.exception;

/**
 * Excepción de cambio de contraseña con código de error específico para que el cliente distinga la causa.
 */
public class PasswordChangeException extends BadRequestException {
    private final String code;

    public PasswordChangeException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() { return code; }
}
