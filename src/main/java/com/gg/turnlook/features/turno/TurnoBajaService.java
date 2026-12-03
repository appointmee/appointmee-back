package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.turno.event.TurnoCanceladoEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancelaciones de turnos derivadas de bajas lógicas y desvinculaciones.
 *
 * <p>Sólo se cancelan los estados que todavía pueden avanzar (PENDIENTE y
 * CONFIRMADO). CANCELADO, REALIZADO y PAGO_RECHAZADO forman parte del
 * histórico y se conservan intactos. La regla se aplica también aquí, además
 * de en las consultas, para que ningún llamador pueda alterar un turno ya
 * cerrado. Este servicio no interactúa con pagos: la cancelación no genera
 * reembolsos ni movimientos financieros.</p>
 */
@Service
@RequiredArgsConstructor
public class TurnoBajaService {

    /** Únicos estados que aún pueden cancelarse; los demás se conservan como histórico. */
    static final List<EstadoTurno> ESTADOS_CANCELABLES =
            List.of(EstadoTurno.PENDIENTE, EstadoTurno.CONFIRMADO);

    private static final Logger log = LoggerFactory.getLogger(TurnoBajaService.class);

    private final TurnoRepository turnoRepo;
    private final NotificacionEventosService notificacionEventosService;

    /** Publicador inyectado por Spring; no-op en las pruebas que construyen el servicio a mano. */
    private ApplicationEventPublisher publicadorEventos = evento -> { };

    /** Inyecta el publicador de eventos de dominio en el contexto de la aplicación. */
    @Autowired
    public void setPublicadorEventos(ApplicationEventPublisher publicadorEventos) {
        this.publicadorEventos = publicadorEventos;
    }

    /**
     * Cancela los turnos cancelables asignados al empleado, en cualquier sucursal y fecha.
     *
     * @param empleadoId empleado dado de baja
     * @return cantidad de turnos que efectivamente pasaron a CANCELADO
     */
    @Transactional
    public int cancelarPorBajaEmpleado(Integer empleadoId) {
        return cancelar(turnoRepo.findCancelablesPorEmpleado(
                empleadoId, ESTADOS_CANCELABLES));
    }

    /**
     * Cancela los turnos cancelables cuyo servicio pertenece a la sucursal dada de baja.
     *
     * @param sucursalId sucursal dada de baja
     * @return cantidad de turnos que efectivamente pasaron a CANCELADO
     */
    @Transactional
    public int cancelarPorBajaSucursal(Integer sucursalId) {
        return cancelar(turnoRepo.findCancelablesPorSucursal(
                sucursalId, ESTADOS_CANCELABLES));
    }

    /**
     * Cancela solo los turnos cancelables de la sucursal en la fecha cerrada;
     * el rango [medianoche, medianoche del día siguiente) incluye toda la jornada.
     *
     * @param sucursalId sucursal afectada por el cierre
     * @param fecha      fecha del cierre excepcional
     * @return cantidad de turnos cancelados, o 0 si falta algún parámetro
     */
    @Transactional
    public int cancelarPorCierreExcepcional(Integer sucursalId, LocalDate fecha) {
        if (sucursalId == null || fecha == null) return 0;
        return cancelar(turnoRepo.findCancelablesPorSucursalYFecha(
                sucursalId, fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay(),
                ESTADOS_CANCELABLES));
    }

    /**
     * Cancela solo los turnos cancelables del empleado asignados en esa sucursal;
     * no alcanza sus turnos en otras sucursales.
     *
     * @param empleadoId empleado desvinculado
     * @param sucursalId sucursal de la que se desvincula
     * @return cantidad de turnos que efectivamente pasaron a CANCELADO
     */
    @Transactional
    public int cancelarPorDesvinculacion(Integer empleadoId, Integer sucursalId) {
        return cancelar(turnoRepo.findCancelablesPorEmpleadoYSucursal(
                empleadoId, sucursalId, ESTADOS_CANCELABLES));
    }

    /**
     * Aplica la baja a cada turno, revalidando el estado porque la consulta y la
     * actualización no son atómicas: otro flujo pudo cerrar el turno mientras tanto.
     * Todos comparten la misma marca de cambio de estado.
     *
     * @param turnos candidatos devueltos por el repositorio
     * @return cantidad de turnos que efectivamente pasaron a CANCELADO
     */
    private int cancelar(List<Turno> turnos) {
        if (turnos == null || turnos.isEmpty()) return 0;

        LocalDateTime ahora = LocalDateTime.now();
        int cancelados = 0;
        for (Turno turno : turnos) {
            if (turno == null || !ESTADOS_CANCELABLES.contains(turno.getEstado())) {
                continue;
            }
            turno.setEstado(EstadoTurno.CANCELADO);
            turno.setFechaModificacionEstado(ahora);
            turnoRepo.save(turno);
            notificar(turno);
            publicadorEventos.publishEvent(new TurnoCanceladoEvent(turno.getId()));
            cancelados++;
        }
        return cancelados;
    }

    /**
     * Notifica la cancelación sin propagar fallos: la baja ya quedó persistida.
     *
     * @param turno turno recién cancelado
     */
    private void notificar(Turno turno) {
        try {
            notificacionEventosService.turnoCancelado(turno);
        } catch (Exception ex) {
            log.warn("No se pudo notificar la cancelación del turno {}. La baja continúa. Causa: {}",
                    turno.getId(), ex.getClass().getSimpleName());
        }
    }
}
