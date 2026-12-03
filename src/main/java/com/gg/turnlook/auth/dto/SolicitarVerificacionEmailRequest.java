package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;

/**
 * Solicitud para iniciar o reanudar el flujo de verificación de email.
 *
 * @param email correo de la cuenta pendiente de verificación
 * @param reenviar indica que el cliente pide explícitamente otro código; {@code null} se trata como
 *                 {@code false}, de modo que recargar la pantalla no reemplaza un código vigente
 */
public record SolicitarVerificacionEmailRequest(
        @NotBlank @Email @Size(max = 150) String email,
        Boolean reenviar
) {}
