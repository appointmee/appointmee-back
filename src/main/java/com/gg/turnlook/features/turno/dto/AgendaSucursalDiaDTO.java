package com.gg.turnlook.features.turno.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AgendaSucursalDiaDTO {
    private List<EmpleadoAgendaDTO> empleados;
    private List<TurnoAgendaDTO> turnos;
}
