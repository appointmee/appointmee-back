package com.gg.turnlook.features.servicio.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Empleado de la sucursal en la pantalla de asignaciones del servicio.
 * Se listan todos los empleados activos, asignados o no.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoAsignacionServicioDTO {

    /** Identificador del empleado. */
    private Integer id;
    /** Nombre del empleado. */
    private String nombre;
    /** Apellido del empleado. */
    private String apellido;
    /** {@code true} si el empleado está habilitado para este servicio. */
    private boolean asignado;
}
