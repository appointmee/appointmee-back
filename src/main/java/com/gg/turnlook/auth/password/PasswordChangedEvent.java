package com.gg.turnlook.auth.password;

/**
 * Evento de dominio publicado tras confirmar un cambio de contraseña.
 * Permite notificar al usuario fuera de la transacción principal.
 *
 * @param email destinatario del aviso de seguridad
 */
public record PasswordChangedEvent(String email) {}
