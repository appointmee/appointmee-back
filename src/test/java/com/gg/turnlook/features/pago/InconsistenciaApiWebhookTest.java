package com.gg.turnlook.features.pago;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.TurnoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Inconsistencia API/webhook (US-PAGO-C10): el webhook sólo aporta el id del pago;
 * el estado siempre se obtiene con {@link PaymentGateway#consultarPago(String)}.
 * Por eso un aviso "aprobado" no puede confirmar un turno si la API dice otra cosa.
 */
class InconsistenciaApiWebhookTest {

    private TurnoService turnoService;
    private PaymentGateway gateway;
    private MercadoPagoService service;

    @BeforeEach
    void setUp() {
        turnoService = mock(TurnoService.class);
        gateway = mock(PaymentGateway.class);
        service = new MercadoPagoService(turnoService, gateway);
    }

    @Test
    @DisplayName("Inconsistencia API/webhook: prevalece el estado rechazado devuelto por la API")
    void apiRechazadaNoConfirmaElTurnoAunqueElWebhookDigaAprobado() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.FAILED));
        when(turnoService.setearPagoRechazado(123)).thenReturn(EstadoTurno.PAGO_RECHAZADO);

        assertEquals("Pago rechazado", service.procesarWebhook(77L));

        verify(turnoService).setearPagoRechazado(123);
        verify(turnoService, never()).setearPagoAprobado(123);
    }

    @Test
    @DisplayName("Inconsistencia API/webhook: pago aprobado pero turno cancelado no se confirma")
    void pagoAprobadoNoRevierteUnTurnoCancelado() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.CAPTURED));
        when(turnoService.setearPagoAprobado(123)).thenReturn(EstadoTurno.CANCELADO);

        assertEquals("Pago aprobado, pero el turno no pudo confirmarse por su estado actual",
                service.procesarWebhook(77L));

        verify(turnoService).setearPagoAprobado(123);
        verify(turnoService, never()).setearPagoRechazado(123);
    }

    @Test
    @DisplayName("Modificación posterior: un estado pendiente atrasado no revierte un turno final")
    void webhookAtrasadoNoModificaUnEstadoFinal() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.AUTHORIZED));
        when(turnoService.verificarTurnoParaWebhook(123)).thenReturn(EstadoTurno.CONFIRMADO);

        assertEquals("El turno ya tiene un estado final; se ignoró el estado pendiente atrasado",
                service.procesarWebhook(77L));

        verify(turnoService, never()).setearPagoAprobado(123);
        verify(turnoService, never()).setearPagoRechazado(123);
    }
}
