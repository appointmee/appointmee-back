package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Días laborables de un empleado en una sucursal, tal como se muestran en el
 * panel. No repite los días de apertura: la sucursal ya los expone en su
 * detalle y el servicio exige que esta lista sea un subconjunto de aquellos.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesDTO {

    /** Empleado al que pertenece la configuración. */
    private Integer empleadoId;
    /** Nombres de día en orden de lunes a domingo; vacía si no trabaja ninguno. */
    private List<String> diasLaborables;
}
