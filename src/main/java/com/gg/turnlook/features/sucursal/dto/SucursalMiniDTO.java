package com.gg.turnlook.features.sucursal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Representación compacta de una sucursal para listados, tarjetas y secciones
 * del Home. No incluye dirección ni galería: esos datos solo aparecen en el
 * detalle.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SucursalMiniDTO {


    private Integer id;
    private String nombre;
    private String categoria;
    private String fotoPerfil;
    /** Promedio redondeado a un decimal; null cuando la sucursal no tiene reseñas. */
    private Double puntuacion;
    /** Cantidad de reseñas; 0 cuando no hay ninguna. */
    private Long cantidadPuntuaciones;
    private List<String> diasApertura;

    /**
     * Pueden ser null en sucursales creadas antes de guardar la ubicación. El
     * Place ID no se expone aquí: solo identifica el lugar en Google Maps.
     */
    private Double latitud;
    private Double longitud;

    /** Indica si la sucursal permite confirmar turnos con pago presencial. */
    private boolean permitePagoEnLocal;

}


