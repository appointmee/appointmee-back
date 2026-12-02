package com.gg.turnlook.features.payout;

import com.gg.turnlook.features.pago.PagoApiService;
import com.gg.turnlook.features.turno.event.PagoRechazadoEvent;
import com.gg.turnlook.features.turno.event.TurnoCanceladoEvent;
import com.gg.turnlook.features.turno.event.TurnoRealizadoEvent;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Suscripción de la preparación de liquidaciones a los eventos del ciclo de vida del turno.
 *
 * <p>Escucha después del commit para que una falla del proveedor de payouts nunca
 * revierta el cambio de estado del turno. Toda excepción queda aislada y se registra
 * sin datos sensibles: la orden pendiente permite reintentar la operación.</p>
 */
@Component
@RequiredArgsConstructor
public class LiquidacionTurnoListener {

    private static final Logger log = LoggerFactory.getLogger(LiquidacionTurnoListener.class);

    private final PagoApiService pagoApiService;

    /**
     * Genera la orden pendiente cuando el turno se realizó con pago capturado.
     *
     * @param evento turno que pasó a REALIZADO
     */
    @TransactionalEventListener
    public void alRealizarTurno(TurnoRealizadoEvent evento) {
        try {
            pagoApiService.liquidarPorTurnoRealizado(evento.turnoId());
        } catch (Exception ex) {
            log.warn("No se pudo liquidar el turno {}. Causa: {}",
                    evento.turnoId(), ex.getClass().getSimpleName());
        }
    }

    /**
     * Devuelve el importe capturado cuando el proveedor rechaza el pago del turno.
     *
     * @param evento pago rechazado
     */
    @TransactionalEventListener
    public void alRechazarPago(PagoRechazadoEvent evento) {
        try {
            pagoApiService.reembolsarPorPagoRechazado(evento.turnoId());
        } catch (Exception ex) {
            log.warn("No se pudo reembolsar el pago rechazado del turno {}. Causa: {}",
                    evento.turnoId(), ex.getClass().getSimpleName());
        }
    }

    /**
     * Anula cualquier orden pendiente y reembolsa el pago capturado del turno cancelado.
     *
     * @param evento turno que pasó a CANCELADO
     */
    @TransactionalEventListener
    public void alCancelarTurno(TurnoCanceladoEvent evento) {
        try {
            pagoApiService.reembolsarPorTurnoCancelado(evento.turnoId());
        } catch (Exception ex) {
            log.warn("No se pudo reembolsar el turno cancelado {}. Causa: {}",
                    evento.turnoId(), ex.getClass().getSimpleName());
        }
    }
}
