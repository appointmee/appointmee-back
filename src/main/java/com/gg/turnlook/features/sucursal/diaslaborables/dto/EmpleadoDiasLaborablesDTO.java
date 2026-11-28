package com.gg.turnlook.features.sucursal.diaslaborables.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/// No repite los dias de apertura: la sucursal ya los expone en su detalle.

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoDiasLaborablesDTO {

    private Integer empleadoId;
    private List<String> diasLaborables;
}
