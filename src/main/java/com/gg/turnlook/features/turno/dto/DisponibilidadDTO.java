package com.gg.turnlook.features.turno.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



/** Horarios libres de un día dentro de la ventana de reservas. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DisponibilidadDTO {

    private LocalDate fecha;
    /** Horarios de inicio, alineados con la granularidad de la sucursal. */
    private List<LocalTime> horarios;
}
