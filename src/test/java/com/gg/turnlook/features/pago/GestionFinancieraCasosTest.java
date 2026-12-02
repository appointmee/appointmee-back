package com.gg.turnlook.features.pago;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.features.ledger.FinancialOperationService;
import com.gg.turnlook.features.ledger.FinancialOperationType;
import com.gg.turnlook.features.pago.dto.RefundRequestDTO;
import com.gg.turnlook.features.payment.PaymentProviderException;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.PayoutProvider;
import com.gg.turnlook.features.payment.SettlementState;
import com.gg.turnlook.features.payment.comandos.PayoutCommand;
import com.gg.turnlook.features.payment.comandos.RefundCommand;
import com.gg.turnlook.features.payment.records.PayoutResult;
import com.gg.turnlook.features.payout.PaymentReleaseRepository;
import com.gg.turnlook.features.payout.PayoutStatus;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Casos de liquidación y reembolso del flujo C (US-PAGO-C10) con
 * {@link PayoutProvider} mockeado. Los casos sin código productivo propio se documentan
 * en {@code docs/pruebas-opcion-c.md}.
 */
class GestionFinancieraCasosTest {

    private PagoRepository pagoRepository;
    private PaymentReleaseRepository releaseRepository;
    private PayoutProvider payoutProvider;
    private FinancialOperationService financialOperationService;
    private SucursalService sucursalService;
    private PagoApiService service;
    private Pago pago;

    @BeforeEach
    void setUp() {
        pagoRepository = mock(PagoRepository.class);
        releaseRepository = mock(PaymentReleaseRepository.class);
        SucursalRepository sucursalRepository = mock(SucursalRepository.class);
        sucursalService = mock(SucursalService.class);
        payoutProvider = mock(PayoutProvider.class);
        financialOperationService = mock(FinancialOperationService.class);
        service = new PagoApiService(pagoRepository, releaseRepository, sucursalRepository,
                sucursalService, payoutProvider, financialOperationService);

        Sucursal sucursal = new Sucursal();
        sucursal.setId(3);
        sucursal.setNombre("Sucursal Centro");
        Usuario cliente = new Usuario("Ana", "Paz", "cliente@example.com", "hash");
        cliente.setId(11);
        Servicio servicio = new Servicio();
        servicio.setNombre("Corte de pelo");
        servicio.setSucursal(sucursal);
        Turno turno = new Turno();
        turno.setId(22);
        turno.setFechaHora(LocalDateTime.of(2026, 12, 1, 10, 0));
        turno.setCliente(cliente);
        turno.setServicio(servicio);
        turno.setEstado(EstadoTurno.CONFIRMADO);

        pago = new Pago();
        pago.setId(1);
        pago.setTurno(turno);
        pago.setSucursal(sucursal);
        pago.setAmount(new BigDecimal("1500.00"));
        pago.setCurrency("ARS");
        pago.setPaymentState(PaymentState.CAPTURED);
        pago.setSettlementState(SettlementState.HELD_POLICY);
        pago.setCreatedAt(LocalDateTime.now());

        when(pagoRepository.findById(1)).thenReturn(Optional.of(pago));
        doAnswer(invocation -> {
            pago.setSettlementState(invocation.getArgument(2));
            return null;
        }).when(financialOperationService).cambiarEstado(
                any(), any(), any(), any(), any(), any());
        conRol("ROLE_EMPLEADOR");
        when(sucursalService.esEmpleadorAca(pago.getSucursal(), "empleador@example.com"))
                .thenReturn(true);
    }

    @AfterEach
    void limpiarSeguridad() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Error de aprobación: un fallo del proveedor no libera el pago")
    void errorDeLiberacionNoLiberaElPago() {
        when(payoutProvider.pay(any(PayoutCommand.class)))
                .thenThrow(new PaymentProviderException("payout caído", new RuntimeException()));

        assertThrows(PaymentProviderException.class,
                () -> service.liquidar(1, "empleador@example.com",
                        new com.gg.turnlook.features.pago.dto.PayoutRequestDTO("Turno realizado")));

        verify(releaseRepository, never()).save(any());
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.RELEASE_PENDING, FinancialOperationType.RELEASE_REQUESTED,
                null, "empleador@example.com");
        assertEquals(SettlementState.RELEASE_PENDING, pago.getSettlementState());
    }

    @Test
    @DisplayName("No asistencia: reembolso con motivo registra el estado y el asiento REFUNDED")
    void noAsistenciaGeneraReembolsoConMotivo() {
        when(releaseRepository.findByPagoIdOrderByIdAsc(1))
                .thenReturn(List.of(release("PAYOUT-1")));
        when(payoutProvider.refund(any(RefundCommand.class)))
                .thenReturn(new PayoutResult("REF-1", PayoutStatus.REFUNDED, "MP-REF-1",
                        LocalDateTime.now()));

        service.reembolsar(1, "empleador@example.com",
                new RefundRequestDTO(new BigDecimal("1500.00"), "No asistió"));

        ArgumentCaptor<RefundCommand> captor = ArgumentCaptor.forClass(RefundCommand.class);
        verify(payoutProvider).refund(captor.capture());
        assertEquals("No asistió", captor.getValue().reason());
        assertEquals("refund-1-1500.00", captor.getValue().idempotencyKey());
        assertEquals(SettlementState.REFUNDED, pago.getSettlementState());
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.REFUNDED, FinancialOperationType.REFUNDED,
                "MP-REF-1", "empleador@example.com");
    }

    @Test
    @DisplayName("Turno cancelado o desvinculación: no se liquida ni se mueve dinero")
    void turnoCanceladoNoGeneraMovimientosFinancieros() {
        pago.setPaymentState(PaymentState.CANCELED);
        pago.getTurno().setEstado(EstadoTurno.CANCELADO);

        assertThrows(ConflictException.class,
                () -> service.liquidar(1, "empleador@example.com",
                        new com.gg.turnlook.features.pago.dto.PayoutRequestDTO("Turno cancelado")));

        verify(payoutProvider, never()).pay(any(PayoutCommand.class));
        verify(payoutProvider, never()).refund(any(RefundCommand.class));
        verify(releaseRepository, never()).save(any());
    }

    @Test
    @DisplayName("Desvinculación: un empleador sin relación con la sucursal no puede liquidar")
    void desvinculacionImpideLiquidar() {
        when(sucursalService.esEmpleadorAca(pago.getSucursal(), "empleador@example.com"))
                .thenReturn(false);

        assertThrows(com.gg.turnlook.common.exception.ForbiddenException.class,
                () -> service.liquidar(1, "empleador@example.com",
                        new com.gg.turnlook.features.pago.dto.PayoutRequestDTO("Turno realizado")));

        verify(payoutProvider, never()).pay(any(PayoutCommand.class));
    }

    @Test
    @DisplayName("Reembolso rechazado por el proveedor: conflict y sin cambio de estado")
    void reembolsoFallidoNoCambiaElEstado() {
        when(releaseRepository.findByPagoIdOrderByIdAsc(1))
                .thenReturn(List.of(release("PAYOUT-1")));
        when(payoutProvider.refund(any(RefundCommand.class)))
                .thenReturn(new PayoutResult("REF-1", PayoutStatus.FAILED, null, LocalDateTime.now()));

        assertThrows(ConflictException.class,
                () -> service.reembolsar(1, "empleador@example.com",
                        new RefundRequestDTO(new BigDecimal("1500.00"), "No asistió")));

        assertEquals(SettlementState.HELD_POLICY, pago.getSettlementState());
        verify(financialOperationService, never()).cambiarEstado(
                any(), any(), any(), any(), any(), any());
    }

    private com.gg.turnlook.features.payout.PaymentRelease release(String referencia) {
        com.gg.turnlook.features.payout.PaymentRelease liberacion =
                new com.gg.turnlook.features.payout.PaymentRelease();
        liberacion.setProviderReference(referencia);
        return liberacion;
    }

    private void conRol(String rol) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("empleador@example.com", null,
                        List.of(new SimpleGrantedAuthority(rol))));
    }
}
