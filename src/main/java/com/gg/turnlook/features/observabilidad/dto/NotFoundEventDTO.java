package com.gg.turnlook.features.observabilidad.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param path ruta relativa al sitio que el frontend no pudo resolver
 * @param referrer URL de origen, opcional y limitada a 2048 caracteres
 */
public record NotFoundEventDTO(
        @NotBlank
        @Size(max = 1024)
        @Pattern(regexp = "^/(?!/).*", message = "La ruta debe ser relativa al sitio")
        String path,
        @Size(max = 2048)
        String referrer
) {
}
