package com.gg.turnlook.auth.dto;

/**
 * Resultado de validar el enlace de recuperación de contraseña.
 *
 * @param valido {@code true} si el token existe y todavía no venció
 * @param expiresInSeconds segundos de vigencia restantes; cero cuando el enlace no es válido
 */
public record EstadoRecuperacionResponse(boolean valido, long expiresInSeconds) {}
