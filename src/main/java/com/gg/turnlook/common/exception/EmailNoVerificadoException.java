package com.gg.turnlook.common.exception;

/**
 * Excepción lanzada cuando las credenciales son válidas pero la cuenta no verificó su email. Incluye un token temporal para continuar el flujo de verificación.
 */
public class EmailNoVerificadoException extends RuntimeException {
    private final String verificationToken;

    public EmailNoVerificadoException(String verificationToken) {
        super("VerificÃ¡ tu email para iniciar sesiÃ³n");
        this.verificationToken = verificationToken;
    }

    public String getVerificationToken() { return verificationToken; }
}
