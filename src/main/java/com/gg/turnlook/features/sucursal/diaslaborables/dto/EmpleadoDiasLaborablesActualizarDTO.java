package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/// Estado final deseado de los dias laborables de un empleado.
/// Una lista vacia significa que el empleado no trabaja ningun dia.

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesActualizarDTO {

    @NotNull(message = "El identificador del empleado es obligatorio")
    private Integer empleadoId;

    @NotNull(message = "La lista de dias laborables es obligatoria")
    private List<String> diasLaborables;
}
