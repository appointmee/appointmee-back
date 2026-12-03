package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;
/**
 * Solicitud de cambio de contraseña del usuario autenticado.
 *
 * @param currentPassword contraseña vigente, requerida para autorizar el cambio
 * @param newPassword nueva contraseña; debe cumplir la política de longitud, mayúsculas,
 *                    minúsculas, dígito y carácter especial
 */
public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 67) @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%&*!_-]).+$") String newPassword) {}
