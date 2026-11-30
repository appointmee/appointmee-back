package com.gg.turnlook.features.usuario;

import com.gg.turnlook.features.imagen.Imagen;

/** Resuelve la URL de la foto de perfil, aplicando un placeholder cuando no hay imagen. */
public final class FotoPerfilUsuario {

    public static final String URL_PREDETERMINADA =
            "https://static.vecteezy.com/system/resources/previews/026/434/409/non_2x/default-avatar-profile-icon-social-media-user-photo-vector.jpg";

    private FotoPerfilUsuario() {
    }

    /**
     * @param imagen foto persistida, o null si el usuario no tiene foto
     * @return la URL válida de la imagen o {@link #URL_PREDETERMINADA}
     */
    public static String resolver(Imagen imagen) {
        if (imagen == null) {
            return URL_PREDETERMINADA;
        }
        return resolver(imagen.getFotoValida());
    }

    /**
     * @param url URL candidata, ya sea de Cloudinary o de una foto cargada por el cliente
     * @return la URL indicada o {@link #URL_PREDETERMINADA} si está vacía
     */
    public static String resolver(String url) {
        if (url == null || url.isBlank()) {
            return URL_PREDETERMINADA;
        }
        return url;
    }
}
