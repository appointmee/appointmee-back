package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;
/**
 * Correo declarado por el cliente para iniciar la recuperación o consultar el estado de verificación.
 *
 * @param email dirección de la cuenta; el servicio no revela si está registrada
 */
public record ForgotPasswordRequest(@NotBlank @Email @Size(max = 150) String email) {}
