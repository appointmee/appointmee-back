package com.gg.turnlook.features.payout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.ledger.FinancialOperationService;
import com.gg.turnlook.features.ledger.FinancialOperationType;
import com.gg.turnlook.features.pago.Pago;
import com.gg.turnlook.features.pago.PagoApiService;
import com.gg.turnlook.features.pago.PagoRepository;
import com.gg.turnlook.features.pago.dto.RefundRequestDTO;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.PayoutProvider;
import com.gg.turnlook.features.payment.SettlementState;
import com.gg.turnlook.features.payment.comandos.PayoutCommand;
import com.gg.turnlook.features.payment.comandos.RefundCommand;
import com.gg.turnlook.features.payment.records.PayoutResult;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Criterios de aceptación de US-PAGO-C06 (SCRUM-358): liquidación, cancelación y reembolsos. */
class LiquidacionPorTurnoTest {

    private PagoRepository pagoRepository;
    private PaymentReleaseRepository releaseRepository;
    private PayoutProvider payoutProvider;
    private FinancialOperationService financialOperationService;
    private SucursalService sucursalService;
    private PagoApiService service;
    private Pago pago;
    private final List<PaymentRelease> ordenesGuardadas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        pagoRepository = mock(PagoRepository.class);
        releaseRepository = mock(PaymentReleaseRepository.class);
        PayoutProvider proveedor = mock(PayoutProvider.class);
        financialOperationService = mock(FinancialOperationService.class);
        sucursalService = mock(SucursalService.class);
        payoutProvider = proveedor;
        service = new PagoApiService(pagoRepository, releaseRepository,
                mock(SucursalRepository.class), sucursalService, payoutProvider,
                financialOperationService);

        Sucursal sucursal = new Sucursal();
        sucursal.setId(3);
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
        turno.setEstado(EstadoTurno.REALIZADO);

        pago = new Pago();
        pago.setId(1);
        pago.setTurno(turno);
        pago.setSucursal(sucursal);
        pago.setAmount(new BigDecimal("1500.00"));
        pago.setCurrency("ARS");
        pago.setPaymentState(PaymentState.CAPTURED);
        pago.setSettlementState(SettlementState.HELD_POLICY);
        pago.setCreatedAt(LocalDateTime.now());

        when(pagoRepository.findByTurnoIdOrderByCreatedAtDesc(22)).thenReturn(List.of(pago));
        when(pagoRepository.findById(1)).thenReturn(java.util.Optional.of(pago));
        doAnswer(invocation -> {
            pago.setSettlementState(invocation.getArgument(2));
            return null;
        }).when(financialOperationService).cambiarEstado(
                any(), any(), any(), any(), any(), any());
        when(releaseRepository.saveAndFlush(any(PaymentRelease.class))).thenAnswer(invocation -> {
            PaymentRelease orden = invocation.getArgument(0);
            ordenesGuardadas.add(orden);
            return orden;
        });
    }

    @AfterEach
    void limpiarSeguridad() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Un turno realizado con pago CAPTURED genera exactamente una orden de liberación")
    void turnoRealizadoGeneraUnaSolaOrdenReleasePendingYLuegoReleased() {
        when(payoutProvider.pay(any(PayoutCommand.class))).thenReturn(new PayoutResult(
                "PAYOUT-1", PayoutStatus.PAID, "MOCK-1", LocalDateTime.now()));

        service.liquidarPorTurnoRealizado(22);
        service.liquidarPorTurnoRealizado(22);

        verify(payoutProvider, times(1)).pay(any(PayoutCommand.class));
        assertEquals(SettlementState.RELEASED, pago.getSettlementState());
        assertEquals(1, ordenesGuardadas.stream()
                .filter(orden -> "payout-1".equals(orden.getIdempotencyKey())).count());
        PaymentRelease orden = ordenesGuardadas.stream()
                .filter(rel -> "payout-1".equals(rel.getIdempotencyKey())).findFirst().orElseThrow();
        assertEquals(ReleaseStatus.RELEASED, orden.getStatus());
        assertEquals("MOCK-1", orden.getProviderReference());
        assertEquals(new BigDecimal("1500.00"), orden.getAmount());
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.RELEASE_PENDING, FinancialOperationType.RELEASE_REQUESTED,
                null, "SISTEMA");
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.RELEASED, FinancialOperationType.RELEASED, "MOCK-1", "SISTEMA");
    }

    @Test
    @DisplayName("La clave de idempotencia existente evita una segunda liberación")
    void ordenDuplicadaNoGeneraOtroPayout() {
        when(releaseRepository.existsByIdempotencyKey("payout-1")).thenReturn(true);

        service.liquidarPorTurnoRealizado(22);

        verifyNoInteractions(payoutProvider);
        verify(releaseRepository, never()).saveAndFlush(any());
        assertEquals(SettlementState.HELD_POLICY, pago.getSettlementState());
    }

    @Test
    @DisplayName("Sin pago capturado no se genera ninguna orden de liberación")
    void turnoRealizadoSinPagoCapturadoNoGeneraPayout() {
        when(pagoRepository.findByTurnoIdOrderByCreatedAtDesc(22)).thenReturn(List.of());

        service.liquidarPorTurnoRealizado(22);

        verifyNoInteractions(payoutProvider);
        verify(releaseRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Pago rechazado por el proveedor: REFUND_PENDING y reembolso simulado")
    void liberacionRechazadaDerivaEnReembolso() {
        when(payoutProvider.pay(any(PayoutCommand.class))).thenReturn(new PayoutResult(
                "PAYOUT-1", PayoutStatus.FAILED, null, LocalDateTime.now()));
        when(releaseRepository.findByPagoIdOrderByIdAsc(1)).thenReturn(List.of());
        when(payoutProvider.refund(any(RefundCommand.class))).thenReturn(new PayoutResult(
                "REF-1", PayoutStatus.REFUNDED, "MOCK-REF-1", LocalDateTime.now()));

        service.liquidarPorTurnoRealizado(22);

        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.REFUND_PENDING, FinancialOperationType.RELEASE_FAILED,
                null, "SISTEMA");
        verify(payoutProvider).refund(any(RefundCommand.class));
        assertEquals(SettlementState.REFUNDED, pago.getSettlementState());
        assertEquals(1, ordenesGuardadas.stream()
                .filter(orden -> "refund-1-1500.00".equals(orden.getIdempotencyKey())).count());
    }

    @Test
    @DisplayName("Turno cancelado antes de realizarse no genera payout y cancela la orden pendiente")
    void turnoCanceladoNoGeneraPayoutYReembolsa() {
        PaymentRelease pendiente = new PaymentRelease();
        pendiente.setPago(pago);
        pendiente.setStatus(ReleaseStatus.PENDING);
        when(releaseRepository.findByPagoIdOrderByIdAsc(1)).thenReturn(List.of(pendiente));
        when(payoutProvider.refund(any(RefundCommand.class))).thenReturn(new PayoutResult(
                "REF-1", PayoutStatus.REFUNDED, "MOCK-REF-1", LocalDateTime.now()));

        service.reembolsarPorTurnoCancelado(22);

        verify(payoutProvider, never()).pay(any(PayoutCommand.class));
        assertEquals(ReleaseStatus.CANCELED, pendiente.getStatus());
        verify(payoutProvider).refund(any(RefundCommand.class));
        assertEquals(SettlementState.REFUNDED, pago.getSettlementState());
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.REFUND_PENDING, FinancialOperationType.REFUND_REQUESTED,
                "PAYOUT-1", "SISTEMA");
        verify(financialOperationService).cambiarEstado(pago, PaymentState.CAPTURED,
                SettlementState.REFUNDED, FinancialOperationType.REFUNDED,
                "MOCK-REF-1", "SISTEMA");
    }

    @Test
    @DisplayName("Pago rechazado por la pasarela: REFUND_PENDING y reembolso simulado")
    void pagoRechazadoPorLaPasarelaDerivaEnReembolso() {
        pago.setPaymentState(PaymentState.FAILED);
        when(releaseRepository.findByPagoIdOrderByIdAsc(1)).thenReturn(List.of());
        when(payoutProvider.refund(any(RefundCommand.class))).thenReturn(new PayoutResult(
                "REF-1", PayoutStatus.REFUNDED, "MOCK-REF-1", LocalDateTime.now()));

        service.reembolsarPorPagoRechazado(22);

        verify(financialOperationService).cambiarEstado(pago, PaymentState.FAILED,
                SettlementState.REFUND_PENDING, FinancialOperationType.REFUND_REQUESTED,
                "PAYOUT-1", "SISTEMA");
        verify(payoutProvider).refund(any(RefundCommand.class));
        assertEquals(SettlementState.REFUNDED, pago.getSettlementState());
        assertEquals(1, ordenesGuardadas.stream()
                .filter(orden -> "refund-1-1500.00".equals(orden.getIdempotencyKey())).count());
    }

    @Test
    @DisplayName("El reembolso parcial queda auditado con su importe y motivo")
    void reembolsoParcialQuedaAuditado() {
        conRol("ROLE_ADMINISTRADOR");
        PaymentRelease liberacion = new PaymentRelease();
        liberacion.setProviderReference("MOCK-1");
        when(releaseRepository.findByPagoIdOrderByIdAsc(1)).thenReturn(List.of(liberacion));
        when(payoutProvider.refund(any(RefundCommand.class))).thenReturn(new PayoutResult(
                "REF-1", PayoutStatus.REFUNDED, "MOCK-REF-1", LocalDateTime.now()));

        service.reembolsar(1, "admin@example.com",
                new RefundRequestDTO(new BigDecimal("500.00"), "No asistió"));

        ArgumentCaptor<RefundCommand> captor = ArgumentCaptor.forClass(RefundCommand.class);
        verify(payoutProvider).refund(captor.capture());
        assertEquals("refund-1-500.00", captor.getValue().idempotencyKey());
        PaymentRelease auditoria = ordenesGuardadas.stream()
                .filter(orden -> "refund-1-500.00".equals(orden.getIdempotencyKey()))
                .findFirst().orElseThrow();
        assertEquals(ReleaseStatus.REFUNDED, auditoria.getStatus());
        assertEquals(new BigDecimal("500.00"), auditoria.getAmount());
        assertEquals("No asistió", auditoria.getReason());
    }

    @Test
    @DisplayName("El historial de reembolsos se consulta por pago y estado")
    void consultarHistorialDeReembolsos() {
        conRol("ROLE_ADMINISTRADOR");
        PaymentRelease auditoria = new PaymentRelease();
        auditoria.setId(9L);
        auditoria.setPago(pago);
        auditoria.setAmount(new BigDecimal("700.00"));
        auditoria.setReason("Reembolso parcial");
        auditoria.setProviderReference("MOCK-REF-1");
        auditoria.setStatus(ReleaseStatus.REFUNDED);
        auditoria.setRequestedAt(LocalDateTime.now());
        when(releaseRepository.findByPagoIdAndStatusOrderByIdAsc(1, ReleaseStatus.REFUNDED))
                .thenReturn(List.of(auditoria));

        var reembolsos = service.listarReembolsos(1, "admin@example.com");

        assertEquals(1, reembolsos.size());
        assertEquals(new BigDecimal("700.00"), reembolsos.get(0).monto());
        assertEquals("Reembolso parcial", reembolsos.get(0).motivo());
    }

    private void conRol(String rol) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@example.com", null,
                        List.of(new SimpleGrantedAuthority(rol))));
    }
}
