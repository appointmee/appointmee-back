package com.gg.turnlook.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Token de recuperación extraído del enlace enviado por email.
 *
 * @param token valor opaco enviado al usuario; el servicio lo busca por hash
 */
public record PasswordResetTokenRequest(@NotBlank @Size(max = 256) String token) {}
