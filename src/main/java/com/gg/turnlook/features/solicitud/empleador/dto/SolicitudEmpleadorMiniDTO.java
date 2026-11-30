package com.gg.turnlook.features.solicitud.empleador.dto;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/**
 * Resumen de una solicitud de empleador, proyectado directamente desde la
 * consulta de listado sin cargar la entidad ni sus ubicaciones.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleadorMiniDTO {


    /** Identificador de la solicitud. */
    private Integer id;
    /** Nombre del solicitante. */
    private String nombreUsuario;
    /** Apellido del solicitante. */
    private String apellidoUsuario;
    /** Fecha de envío; segundo criterio de orden junto con el id. */
    private LocalDate fechaSolicitud;

    /** Estado de la solicitud, para mostrar pendientes y resueltas en el mismo listado. */
    private EstadoSolicitud estado;


}



