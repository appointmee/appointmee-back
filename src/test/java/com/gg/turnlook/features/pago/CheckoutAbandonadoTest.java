package com.gg.turnlook.features.pago;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.comandos.CrearCobroCommand;
import com.gg.turnlook.features.payment.records.CobroCreado;
import com.gg.turnlook.features.payment.records.PagoProveedor;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoService;
import com.gg.turnlook.features.usuario.Usuario;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Abandono de checkout (US-PAGO-C10): el cobro queda CREATED y el turno sigue pendiente
 * hasta que venza el plazo. No existe hoy un evento de "abandono" ni un registro de Pago
 * en este contrato heredado; se documenta en {@code docs/pruebas-opcion-c.md}.
 */
class CheckoutAbandonadoTest {

    private TurnoService turnoService;
    private PaymentGateway gateway;
    private MercadoPagoService service;
    private Turno turno;

    @BeforeEach
    void setUp() {
        turnoService = mock(TurnoService.class);
        gateway = mock(PaymentGateway.class);
        service = new MercadoPagoService(turnoService, gateway);
        turno = turnoPendiente();
    }

    @Test
    @DisplayName("Abandono de checkout: se entrega el init_point y el turno queda pendiente")
    void checkoutAbandonadoNoConfirmaNiRechazaElTurno() {
        when(turnoService.listarTurnoPorId(5)).thenReturn(turno);
        when(gateway.crearCobro(any(CrearCobroCommand.class)))
                .thenReturn(new CobroCreado("PREF-5", "https://init", "5", PaymentState.CREATED));

        assertEquals("https://init", service.pagar(5, "cliente@example.com"));

        verify(turnoService, never()).setearPagoAprobado(5);
        verify(turnoService, never()).setearPagoRechazado(5);
        assertEquals(EstadoTurno.PENDIENTE, turno.getEstado());
    }

    @Test
    @DisplayName("Abandono de checkout: un webhook CREATED no cambia el turno pendiente")
    void webhookDeCheckoutAbandonadoNoModificaElTurno() {
        when(gateway.consultarPago("77"))
                .thenReturn(new PagoProveedor("77", "5", PaymentState.CREATED));
        when(turnoService.verificarTurnoParaWebhook(5)).thenReturn(EstadoTurno.PENDIENTE);

        assertEquals("Pago pendiente de resolución", service.procesarWebhook(77L));

        verify(turnoService, never()).setearPagoAprobado(5);
        verify(turnoService, never()).setearPagoRechazado(5);
    }

    private Turno turnoPendiente() {
        Usuario cliente = new Usuario("Ana", "Paz", "cliente@example.com", "hash");
        Servicio servicio = new Servicio("Corte", "Corte de pelo", 30,
                new BigDecimal("1500.00"), null);
        Turno turno = new Turno();
        turno.setId(5);
        turno.setCliente(cliente);
        turno.setServicio(servicio);
        turno.setEstado(EstadoTurno.PENDIENTE);
        return turno;
    }
}
