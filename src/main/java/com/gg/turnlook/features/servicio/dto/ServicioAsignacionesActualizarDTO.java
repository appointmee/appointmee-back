package com.gg.turnlook.features.servicio.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServicioAsignacionesActualizarDTO {

    /// IDs de empleados habilitados para el servicio. Se interpreta como el
    /// estado final deseado: los empleados de la sucursal no incluidos quedan
    /// desasignados. Null no se acepta para evitar actualizaciones ambiguas.
    @NotNull(message = "La lista de empleados asignados es obligatoria")
    private List<Integer> empleadosIds;
}
