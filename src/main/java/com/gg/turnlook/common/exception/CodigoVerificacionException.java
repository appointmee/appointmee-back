package com.gg.turnlook.common.exception;

import com.gg.turnlook.auth.dto.EstadoVerificacionResponse;

/**
 * Excepción del flujo de verificación de email con código de error y estado actual para que el cliente pueda reaccionar sin perder contexto.
 */
public class CodigoVerificacionException extends BadRequestException {
    private final String code;
    private final EstadoVerificacionResponse estado;

    public CodigoVerificacionException(String code, EstadoVerificacionResponse estado) {
        super("EMAIL_ALREADY_VERIFIED".equals(code)
                ? "La cuenta ya estÃ¡ verificada"
                : "VERIFICATION_ATTEMPTS_EXCEEDED".equals(code)
                    ? "Alcanzaste el mÃ¡ximo de intentos. PedÃ­ un cÃ³digo nuevo."
                    : "El cÃ³digo es incorrecto o venciÃ³");
        this.code = code;
        this.estado = estado;
    }

    public String getCode() { return code; }
    public EstadoVerificacionResponse getEstado() { return estado; }
}
