package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SucursalDiasLaborablesActualizarDTO {

    /// Varios empleados se guardan en una sola operacion.
    @NotNull(message = "La lista de cambios es obligatoria")
    @Valid
    private List<EmpleadoDiasLaborablesActualizarDTO> cambios;
}
