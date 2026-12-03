package com.gg.turnlook.features.imagen;

/** Tipos de imagen admitidos y carpeta de Cloudinary asociada a cada uno. */
public enum ImagenCloudinaryTipo {
    PERFIL("perfiles"),
    SUCURSAL("sucursales"),
    SERVICIO("servicios"),
    GALERIA("galerias");

    private final String carpeta;

    ImagenCloudinaryTipo(String carpeta) {
        this.carpeta = carpeta;
    }

    /** @return nombre de la carpeta destino dentro de appointmee/. */
    public String getCarpeta() {
        return carpeta;
    }
}
