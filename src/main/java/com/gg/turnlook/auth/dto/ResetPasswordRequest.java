package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;
/**
 * Datos necesarios para fijar una contraseña nueva durante la recuperación.
 *
 * @param token token de recuperación vigente enviado por email
 * @param newPassword contraseña nueva; debe cumplir la política de complejidad definida en el endpoint
 */
public record ResetPasswordRequest(@NotBlank @Size(max = 256) String token, @NotBlank @Size(min = 8, max = 67) @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%&*!_-]).+$") String newPassword) {}
