package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancelaciones de turnos derivadas de bajas lógicas y desvinculaciones.
 */
@Service
@RequiredArgsConstructor
public class TurnoBajaService {

    static final List<EstadoTurno> ESTADOS_CANCELABLES =
            List.of(EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);

    private static final Logger log = LoggerFactory.getLogger(TurnoBajaService.class);

    private final TurnoRepository turnoRepo;
    private final NotificacionEventosService notificacionEventosService;

    @Transactional
    public int cancelarPorBajaEmpleado(Integer empleadoId) {
        return cancelar(turnoRepo.findCancelablesPorEmpleado(
                empleadoId, ESTADOS_CANCELABLES));
    }

    @Transactional
    public int cancelarPorBajaSucursal(Integer sucursalId) {
        return cancelar(turnoRepo.findCancelablesPorSucursal(
                sucursalId, ESTADOS_CANCELABLES));
    }

    @Transactional
    public int cancelarPorCierreExcepcional(Integer sucursalId, LocalDate fecha) {
        if (sucursalId == null || fecha == null) return 0;
        return cancelar(turnoRepo.findCancelablesPorSucursalYFecha(
                sucursalId, fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay(),
                ESTADOS_CANCELABLES));
    }

    @Transactional
    public int cancelarPorDesvinculacion(Integer empleadoId, Integer sucursalId) {
        return cancelar(turnoRepo.findCancelablesPorEmpleadoYSucursal(
                empleadoId, sucursalId, ESTADOS_CANCELABLES));
    }

    private int cancelar(List<Turno> turnos) {
        if (turnos == null || turnos.isEmpty()) return 0;

        LocalDateTime ahora = LocalDateTime.now();
        int cancelados = 0;
        for (Turno turno : turnos) {
            if (turno == null || !ESTADOS_CANCELABLES.contains(turno.getEstado())) {
                continue;
            }
            EstadoTurno estadoAnterior = turno.getEstado();
            turno.setEstado(EstadoTurno.CANCELADO);
            turno.setFechaModificacionEstado(ahora);
            turnoRepo.save(turno);
            notificar(turno, estadoAnterior);
            cancelados++;
        }
        return cancelados;
    }

    private void notificar(Turno turno, EstadoTurno estadoAnterior) {
        try {
            notificacionEventosService.turnoCambioEstado(turno, estadoAnterior);
        } catch (Exception ex) {
            log.warn("No se pudo notificar la cancelación del turno {}. La baja continúa. Causa: {}",
                    turno.getId(), ex.getClass().getSimpleName());
        }
    }
}
