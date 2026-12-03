package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Lote de cambios de días laborables de una sucursal. Se aplica en una sola
 * transacción; los empleados que no aparecen en la lista no se modifican.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SucursalDiasLaborablesActualizarDTO {

    /** Varios empleados se guardan en una sola operación. */
    @NotNull(message = "La lista de cambios es obligatoria")
    @Valid
    private List<EmpleadoDiasLaborablesActualizarDTO> cambios;
}
