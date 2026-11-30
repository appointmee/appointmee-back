package com.gg.turnlook.features.imagen.dto;

/**
 * @param url URL segura devuelta por Cloudinary
 * @param publicId identificador del recurso en Cloudinary
 * @param nombreArchivo nombre original del archivo subido
 * @param tokenCancelacion autorización para descartar la subida pendiente
 */
public record ImagenSubidaDTO(String url, String publicId, String nombreArchivo, String tokenCancelacion) {
    /** Variante sin token, usada antes de generar la autorización de descarte. */
    public ImagenSubidaDTO(String url, String publicId, String nombreArchivo) {
        this(url, publicId, nombreArchivo, null);
    }
}
