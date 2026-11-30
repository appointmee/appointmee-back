package com.gg.turnlook.features.servicio.dto;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;







/**
 * Detalle público de un servicio, con la foto resuelta, las puntuaciones
 * agregadas y los datos de la sucursal que lo ofrece.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServicioResponseDTO {


     /** Identificador del servicio. */
     private Integer id;
     /** Nombre del servicio. */
     private String nombre;
     /** Descripción del servicio. */
     private String descripcion;
     /** Duración en minutos. */
     private Integer duracion;
     /** Precio del servicio. */
     private BigDecimal precio;
     /** URL de la imagen, o {@code null} si no tiene foto. */
     private String fotoPerfil;
     /** Promedio de reseñas con un decimal; {@code null} si no hay reseñas. */
     private Double puntuacion;
     /** Cantidad de reseñas consideradas en el promedio. */
     private Long cantidadPuntuaciones;
     /** Nombre de la sucursal. */
     private String nombreSucursal;
     /** Dirección de la sucursal. */
     private String direccionSucursal;
     /** Categoría de la sucursal en mayúsculas. */
     private String categoriaSucursal;


}





