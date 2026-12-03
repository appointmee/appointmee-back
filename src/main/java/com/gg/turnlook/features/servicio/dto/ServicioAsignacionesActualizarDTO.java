package com.gg.turnlook.features.servicio.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cuerpo del reemplazo de asignaciones de un servicio.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServicioAsignacionesActualizarDTO {

    /**
     * Estado final deseado de los empleados habilitados: quienes no figuren
     * quedan desasignados. Se exige una lista (puede estar vacía) para evitar
     * actualizaciones ambiguas; ids nulos, repetidos o ajenos a la sucursal se rechazan.
     */
    @NotNull(message = "La lista de empleados asignados es obligatoria")
    private List<Integer> empleadosIds;
}
