package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;
/**
 * Solicitud de renovación de sesión mediante refresh token.
 *
 * @param refreshToken token opaco que se valida por hash y se rota al emitir uno nuevo
 */
public record RefreshTokenRequest(@NotBlank @Size(max = 256) String refreshToken) {}
