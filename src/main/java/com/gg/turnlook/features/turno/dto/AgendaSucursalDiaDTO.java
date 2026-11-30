package com.gg.turnlook.features.turno.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Agenda de una sucursal para un día: empleados con columna propia y turnos visibles. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AgendaSucursalDiaDTO {
    /** Empleados activos que tienen configurado trabajar ese día de la semana. */
    private List<EmpleadoAgendaDTO> empleados;
    /** Turnos del día, ya depurados de superposiciones dentro de cada empleado. */
    private List<TurnoAgendaDTO> turnos;
}
