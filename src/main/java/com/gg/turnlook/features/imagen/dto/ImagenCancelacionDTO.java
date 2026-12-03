package com.gg.turnlook.features.imagen.dto;

/**
 * @param publicId identificador de la imagen pendiente
 * @param tokenCancelacion token devuelto por el endpoint de subida
 */
public record ImagenCancelacionDTO(String publicId, String tokenCancelacion) {
}
