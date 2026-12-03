package com.gg.turnlook.auth.dto;
import jakarta.validation.constraints.*;
/**
 * Respuesta genérica para operaciones de autenticación que solo deben informar un resultado al cliente.
 *
 * @param message texto descriptivo del resultado
 */
public record MessageResponse(String message) {}
