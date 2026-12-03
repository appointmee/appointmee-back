package com.gg.turnlook.auth.dto;

import com.gg.turnlook.features.usuario.dto.UsuarioMeDTO;

/**
 * Resultado de verificar el email: incluye una sesión lista para usar y el perfil mínimo del usuario.
 *
 * @param message texto informativo para el cliente
 * @param token access token JWT emitido al confirmar la cuenta
 * @param accessToken alias del mismo access token, conservado por compatibilidad con clientes anteriores
 * @param refreshToken token opaco para renovar la sesión
 * @param expiresIn segundos de validez del access token
 * @param usuario datos mínimos del perfil (id, roles y foto) tras la verificación
 */
public record VerificacionEmailResponse(
        String message,
        String token,
        String accessToken,
        String refreshToken,
        long expiresIn,
        UsuarioMeDTO usuario
) {}
