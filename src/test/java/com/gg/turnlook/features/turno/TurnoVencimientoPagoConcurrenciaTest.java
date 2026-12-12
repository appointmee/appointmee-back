package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Verifica que la cancelación automática no gane una carrera contra el pago. */
class TurnoVencimientoPagoConcurrenciaTest {

    private TurnoRepository turnoRepo;
    private NotificacionEventosService notificaciones;
    private TurnoService service;

    @BeforeEach
    void setUp() {
        turnoRepo = mock(TurnoRepository.class);
        notificaciones = mock(NotificacionEventosService.class);
        service = new TurnoService(turnoRepo, mock(UsuarioService.class),
                mock(ServicioService.class), mock(SucursalService.class),
                mock(ReseniaService.class), notificaciones,
                mock(EmpleadoDiasLaborablesService.class),
                mock(CierreExcepcionalService.class), mock(BloqueoUsuario.class),
                mock(UsuarioRepository.class));
    }

    @Test
    void pagoAcreditadoEntreConsultaYActualizacionNoSeRechaza() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = turno(EstadoTurno.PENDIENTE, LocalDate.now().plusDays(1).atTime(12, 0), hace25);
        when(turnoRepo.findPendientesVencidos(eq(EstadoTurno.PENDIENTE), any()))
                .thenReturn(List.of(turno));
        // Simula que el pago confirmó el turno después de la consulta.
        when(turnoRepo.rechazarPendienteVencidoSiEs(anyInt(), eq(EstadoTurno.PENDIENTE),
                eq(EstadoTurno.PAGO_RECHAZADO), any()))
                .thenReturn(0);

        assertEquals(0, service.cancelarTurnosPendientesVencidos());

        assertEquals(EstadoTurno.PENDIENTE, turno.getEstado());
        verify(notificaciones, never()).turnoCambioEstado(any(), any(), any());
    }

    @Test
    void laActualizacionUsaEstadoPlazoYPagoAcreditadoComoGuardas() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = turno(EstadoTurno.PENDIENTE, LocalDate.now().plusDays(1).atTime(12, 0), hace25);
        when(turnoRepo.findPendientesVencidos(eq(EstadoTurno.PENDIENTE), any()))
                .thenReturn(List.of(turno));
        when(turnoRepo.rechazarPendienteVencidoSiEs(anyInt(), eq(EstadoTurno.PENDIENTE),
                eq(EstadoTurno.PAGO_RECHAZADO), any()))
                .thenReturn(1);
        when(turnoRepo.findByIdConDetalles(turno.getId())).thenReturn(java.util.Optional.of(turno));

        assertEquals(1, service.cancelarTurnosPendientesVencidos());

        ArgumentCaptor<LocalDateTime> limite = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(turnoRepo).rechazarPendienteVencidoSiEs(eq(turno.getId()), eq(EstadoTurno.PENDIENTE),
                eq(EstadoTurno.PAGO_RECHAZADO), limite.capture());
        assertEquals(20, Math.round(java.time.Duration.between(
                limite.getValue(), LocalDateTime.now()).toMinutes()));
        verify(notificaciones).turnoCambioEstado(any(com.gg.turnlook.features.turno.Turno.class),
                eq(com.gg.turnlook.features.turno.EstadoTurno.PENDIENTE),
                eq(com.gg.turnlook.features.turno.EstadoTurno.PAGO_RECHAZADO));
    }

    @Test
    void turnoDelMismoDiaUsaGuardaDeDiezMinutos() {
        LocalDateTime hace15 = LocalDateTime.now().minusMinutes(15);
        Turno turno = turno(EstadoTurno.PENDIENTE, LocalDate.now().atTime(12, 0), hace15);
        when(turnoRepo.findPendientesVencidos(eq(EstadoTurno.PENDIENTE), any()))
                .thenReturn(List.of(turno));
        when(turnoRepo.rechazarPendienteVencidoSiEs(anyInt(), eq(EstadoTurno.PENDIENTE),
                eq(EstadoTurno.PAGO_RECHAZADO), any()))
                .thenReturn(1);
        when(turnoRepo.findByIdConDetalles(turno.getId())).thenReturn(java.util.Optional.of(turno));

        service.cancelarTurnosPendientesVencidos();

        ArgumentCaptor<LocalDateTime> limite = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(turnoRepo).rechazarPendienteVencidoSiEs(eq(turno.getId()), eq(EstadoTurno.PENDIENTE),
                eq(EstadoTurno.PAGO_RECHAZADO), limite.capture());
        assertEquals(10, Math.round(java.time.Duration.between(
                limite.getValue(), LocalDateTime.now()).toMinutes()));
    }

    private Turno turno(EstadoTurno estado, LocalDateTime fechaHora, LocalDateTime fechaReserva) {
        Turno turno = new Turno();
        turno.setId(77);
        turno.setEstado(estado);
        turno.setFechaHora(fechaHora);
        turno.setFechaReserva(fechaReserva);
        turno.setFechaModificacionEstado(fechaReserva);
        return turno;
    }
}
