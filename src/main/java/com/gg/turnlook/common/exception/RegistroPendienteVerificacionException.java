package com.gg.turnlook.common.exception;

/**
 * Excepción de conflicto cuando ya existe una cuenta pendiente de verificación para el email solicitado.
 */
public class RegistroPendienteVerificacionException extends ConflictException {
    public RegistroPendienteVerificacionException() {
        super("Ya existe una cuenta pendiente de verificaciÃ³n con ese email. IniciÃ¡ sesiÃ³n para verificarla o restablecÃ© tu contraseÃ±a si no la recordÃ¡s.");
    }
}
