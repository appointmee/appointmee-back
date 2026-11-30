package com.gg.turnlook.features.servicio.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;


/**
 * Resumen de un servicio en el listado de una sucursal, con foto y puntuación
 * agregada obtenidas en lote para toda la lista.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServicioMiniDTO {


    /** Identificador del servicio. */
    private Integer id;
    /** Nombre del servicio. */
    private String nombre;
    /** Duración en minutos. */
    private Integer duracion;
    /** Precio del servicio. */
    private BigDecimal precio;
    /** Descripción del servicio. */
    private String descripcion;
    /** URL de la imagen, o {@code null} si no tiene foto. */
    private String fotoPerfil;
    /** Promedio de reseñas con un decimal; {@code null} si no hay reseñas. */
    private Double puntuacion;
    /** Cantidad de reseñas consideradas en el promedio. */
    private Long cantidadPuntuaciones;

}




