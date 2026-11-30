package com.gg.turnlook.features.solicitud.empleado.dto;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;





/**
 * Resumen de una invitación en el listado del empleado invitado.
 * La consulta solo incluye solicitudes de sucursales activas.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleadoMiniPropiaDTO {


    /** Identificador de la invitación. */
    private Integer id;
    /** Nombre de la sucursal que invitó. */
    private String nombreSucursal;
    /** Fecha de envío; segundo criterio de orden junto con el id. */
    private LocalDate fechaSolicitud;


}



