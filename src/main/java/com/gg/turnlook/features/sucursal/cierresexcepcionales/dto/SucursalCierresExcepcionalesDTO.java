package com.gg.turnlook.features.sucursal.cierresexcepcionales.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * El conjunto completo de fechas cerradas de una sucursal. Se envía y se
 * devuelve el estado final completo para no perder cambios entre operaciones:
 * una fecha ausente se interpreta como "la sucursal atiende ese día".
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SucursalCierresExcepcionalesDTO {

    /** Días sin atención; la validación rechaza la lista nula y sus elementos nulos. */
    @NotNull(message = "La lista de fechas es obligatoria")
    private List<@NotNull(message = "La fecha no puede ser nula") LocalDate> fechas;
}
