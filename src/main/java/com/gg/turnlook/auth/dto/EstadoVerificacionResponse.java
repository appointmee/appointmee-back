package com.gg.turnlook.auth.dto;

/**
 * Estado del flujo de verificación por email, usado tanto para consultarlo como para
 * informar al cliente cuándo puede reenviar el código y cuántos intentos le quedan.
 *
 * @param verificada {@code true} cuando la cuenta ya tiene el email confirmado
 * @param enviado {@code true} si existe un código sin usar, vigente y con intentos disponibles
 * @param enviadoAhora {@code true} solo si esta solicitud emitió efectivamente un código nuevo
 * @param retryAfterSeconds espera obligatoria antes de otro envío: 15 s para el primero y 60 s para los siguientes
 * @param attemptsRemaining intentos de validación restantes sobre un máximo de cinco
 * @param expiresInSeconds segundos de vigencia del código actual; cero si no hay código usable
 */
public record EstadoVerificacionResponse(
        boolean verificada, boolean enviado, boolean enviadoAhora,
        long retryAfterSeconds, int attemptsRemaining, long expiresInSeconds
) {}
