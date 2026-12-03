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
 * Contracargo simulado (US-PAGO-C10): el proveedor informa {@code CHARGED_BACK} y la
 * API —fuente de verdad— se consulta antes de tocar el turno. La traducción del estado
 * del proveedor también está cubierta en {@code MercadoPagoSandboxAdapterTest}.
 */
class ContracargoWebhookTest {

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
    @DisplayName("Contracargo simulado: se consulta la API y el turno queda sin cambios")
    void contracargoNoConfirmaNiRechazaElTurno() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "123", PaymentState.CHARGED_BACK));
        when(turnoService.verificarTurnoParaWebhook(123)).thenReturn(EstadoTurno.CONFIRMADO);

        assertEquals("Contracargo recibido; turno sin cambios", service.procesarWebhook(77L));

        verify(gateway).consultarPago("77");
        verify(turnoService).verificarTurnoParaWebhook(123);
        verify(turnoService, never()).setearPagoAprobado(123);
        verify(turnoService, never()).setearPagoRechazado(123);
    }
}
