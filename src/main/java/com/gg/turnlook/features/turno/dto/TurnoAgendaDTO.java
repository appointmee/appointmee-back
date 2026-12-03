package com.gg.turnlook.features.turno.dto;

import com.gg.turnlook.features.turno.EstadoTurno;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO liviano para agenda diaria (por día). Incluye duración del servicio para
 * calcular fin = fechaHora + duracionMinutos en el cliente o mostrarlo en UI.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TurnoAgendaDTO {

    private Integer id;
    private String nombreServicio;
    private Integer duracionMinutos;
    private LocalDateTime fechaHora;
    private EstadoTurno estadoTurno;

    /** Empleado asignado (nombre/apellido); el id permite agrupar turnos por columna. */
    private String empleadoNombre;
    private String empleadoApellido;
    private Integer empleadoId;

    /** Cliente (para contexto empleador/empleado). */
    private String clienteNombre;
    private String clienteApellido;
}
