package com.gg.turnlook.features.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.pago.MercadoPagoService;
import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.TurnoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * El payload del webhook nunca decide el estado: se consulta siempre la API del proveedor.
 * Además, los eventos atrasados no revierten estados finales (SCRUM-356).
 */
class WebhookApiPrecedenceTest {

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
    void webhookAprobadoPeroApiRechazadaPrevaleceLaApi() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.FAILED));
        when(turnoService.setearPagoRechazado(123)).thenReturn(EstadoTurno.PAGO_RECHAZADO);

        assertEquals("Pago rechazado", service.procesarWebhook(77L));

        verify(turnoService).setearPagoRechazado(123);
        verify(turnoService, never()).setearPagoAprobado(123);
    }

    @Test
    void eventoFueraDeOrdenNoRevierteUnTurnoConfirmado() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.AUTHORIZED));
        when(turnoService.verificarTurnoParaWebhook(123)).thenReturn(EstadoTurno.CONFIRMADO);

        assertEquals("El turno ya tiene un estado final; se ignoró el estado pendiente atrasado",
                service.procesarWebhook(77L));

        verify(turnoService, never()).setearPagoAprobado(123);
        verify(turnoService, never()).setearPagoRechazado(123);
    }
}
