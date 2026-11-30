package com.gg.turnlook.features.turno;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Revisión periódica de turnos pendientes de pago.
 *
 * <p>El componente no contiene reglas de negocio: delega en {@link TurnoService}, que
 * aplica el plazo de {@link PlazoPagoTurno} y la actualización condicional para no
 * rechazar un turno con un pago acreditado en paralelo.</p>
 */
@Component
public class TurnoScheduler {

    private final TurnoService turnoService;

    public TurnoScheduler(TurnoService turnoService) {
        this.turnoService = turnoService;
    }

    /**
     * Ejecuta cada minuto la revisión de plazos: los turnos PENDIENTE que superaron
     * el plazo pasan a PAGO_RECHAZADO, salvo que exista un pago CAPTURED para ellos.
     */
    @Scheduled(fixedRate = 60000)
    public void cancelarTurnosPendientesVencidos() {
        turnoService.cancelarTurnosPendientesVencidos();
    }
}
