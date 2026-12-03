package com.gg.turnlook.features.usuario.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/** Empleado con su foto resuelta y el resumen de reseñas de la sucursal. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoResponseDTO {

    private Integer id;
    private String nombre;
    private String apellido;
    private String urlFotoPerfil;
    /** Promedio de las reseñas del empleado, o null si no tiene. */
    private Double puntuacion;
    /** Cantidad de reseñas consideradas en el promedio. */
    private Long cantidadPuntuaciones;

}




