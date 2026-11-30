package com.gg.turnlook.features.solicitud.empleado.dto;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;





/**
 * Resumen de una invitación en el listado de la sucursal que la envió.
 * La consulta solo incluye solicitudes de sucursales activas.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleadoMiniSucursalDTO {


    /** Identificador de la invitación. */
    private Integer id;
    /** Nombre del usuario invitado. */
    private String nombreEmpleado;
    /** Apellido del usuario invitado. */
    private String apellidoEmpleado;
    /** Fecha de envío; segundo criterio de orden junto con el id. */
    private LocalDate fechaSolicitud;


}




