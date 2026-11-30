package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Estado final deseado de los días laborables de un empleado en una sucursal.
 * Una lista vacía significa que el empleado no trabaja ningún día y elimina su
 * configuración; no es lo mismo que no enviar el empleado, que lo deja intacto.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesActualizarDTO {

    @NotNull(message = "El identificador del empleado es obligatorio")
    private Integer empleadoId;

    /** Nombres de día; se valida que sean días de apertura de la sucursal. */
    @NotNull(message = "La lista de dias laborables es obligatoria")
    private List<String> diasLaborables;
}
