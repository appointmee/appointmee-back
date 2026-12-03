package com.gg.turnlook.auth.dto;

import jakarta.validation.constraints.*;

/**
 * Código de seis dígitos enviado al correo del usuario durante la verificación.
 *
 * @param email correo al que se envió el código
 * @param codigo código numérico de seis dígitos; los intentos fallidos se contabilizan en la entidad de verificación
 */
public record VerificarEmailRequest(
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Pattern(regexp = "[0-9]{6}", message = "El código debe tener 6 dígitos") String codigo
) {}
