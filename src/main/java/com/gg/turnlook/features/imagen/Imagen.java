package com.gg.turnlook.features.imagen;

import com.gg.turnlook.features.sucursal.Sucursal;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/**
 * Recurso de imagen. Una fila puede ser una foto de perfil (referenciada por
 * usuarios, sucursales o servicios) o una imagen de galería (sucursal_id).
 * publicId permite localizar y borrar el archivo en Cloudinary.
 */
@Entity
@Table(name = "imagenes")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Imagen {



    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;


    /** URL de Cloudinary; se deja vacía hasta que se concreta la subida. */
    @Column(nullable = true, length = 1000)
    private String url;

    /** Identificador del recurso en Cloudinary; null en imágenes creadas por URL. */
    @Column(name = "public_id", length = 255)
    private String publicId;

    /** Solo se completa para las imágenes de la galería de una sucursal. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;




    // Cloudinary es el unico proveedor de imagenes. Si no hay URL (por ejemplo,
    // una foto de perfil opcional), se devuelve null y la capa de presentacion
    // se encarga de mostrar el placeholder correspondiente.
    public String getFotoValida(){
        return this.url;
    }

}



