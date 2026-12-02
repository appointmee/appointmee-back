package com.gg.turnlook.features.payout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.pago.PagoApiService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;
import com.gg.turnlook.features.turno.TurnoService;
import com.gg.turnlook.features.turno.event.PagoRechazadoEvent;
import com.gg.turnlook.features.turno.event.TurnoCanceladoEvent;
import com.gg.turnlook.features.turno.event.TurnoRealizadoEvent;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/** Verifica la suscripción de la liquidación a los eventos del turno (SCRUM-358). */
class LiquidacionEventosTest {

    @Test
    @DisplayName("El listener de liquidación reacciona a turno realizado y cancelado")
    void listenerSuscriptoAEventsDelTurno() {
        PagoApiService pagoApiService = mock(PagoApiService.class);
        LiquidacionTurnoListener listener = new LiquidacionTurnoListener(pagoApiService);

        listener.alRealizarTurno(new TurnoRealizadoEvent(22));
        listener.alCancelarTurno(new TurnoCanceladoEvent(22));
        listener.alRechazarPago(new PagoRechazadoEvent(22));

        verify(pagoApiService).liquidarPorTurnoRealizado(22);
        verify(pagoApiService).reembolsarPorTurnoCancelado(22);
        verify(pagoApiService).reembolsarPorPagoRechazado(22);
    }

    @Test
    @DisplayName("Finalizar un turno publica el evento de liquidación")
    void finalizarTurnoPublicaEventoDeRealizado() {
        TurnoRepository turnoRepo = mock(TurnoRepository.class);
        SucursalService sucursalService = mock(SucursalService.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        TurnoService service = new TurnoService(turnoRepo, mock(UsuarioService.class),
                mock(ServicioService.class), sucursalService, mock(ReseniaService.class),
                mock(NotificacionEventosService.class), mock(EmpleadoDiasLaborablesService.class),
                mock(CierreExcepcionalService.class), mock(BloqueoUsuario.class),
                mock(UsuarioRepository.class));
        service.setPublicadorEventos(publisher);

        Turno turno = turno(EstadoTurno.CONFIRMADO);
        when(turnoRepo.findByIdConDetalles(22)).thenReturn(Optional.of(turno));
        when(sucursalService.enSucursal("empleado@example.com", turno.getServicio().getSucursal()))
                .thenReturn(true);

        service.finalizarTurno(22, "empleado@example.com");

        ArgumentCaptor<TurnoRealizadoEvent> captor =
                ArgumentCaptor.forClass(TurnoRealizadoEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertEquals(22, captor.getValue().turnoId());
    }

    @Test
    @DisplayName("Cancelar un turno publica el evento de reembolso")
    void cancelarTurnoPublicaEventoDeCancelado() {
        TurnoRepository turnoRepo = mock(TurnoRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        TurnoService service = new TurnoService(turnoRepo, mock(UsuarioService.class),
                mock(ServicioService.class), mock(SucursalService.class),
                mock(ReseniaService.class), mock(NotificacionEventosService.class),
                mock(EmpleadoDiasLaborablesService.class), mock(CierreExcepcionalService.class),
                mock(BloqueoUsuario.class), mock(UsuarioRepository.class));
        service.setPublicadorEventos(publisher);

        Turno turno = turno(EstadoTurno.CONFIRMADO);
        when(turnoRepo.findByIdConDetalles(22)).thenReturn(Optional.of(turno));

        service.cancelarTurno(22, "empleador@example.com");

        ArgumentCaptor<TurnoCanceladoEvent> captor =
                ArgumentCaptor.forClass(TurnoCanceladoEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertEquals(22, captor.getValue().turnoId());
    }

    @Test
    @DisplayName("Rechazar el pago publica el evento de reembolso")
    void pagoRechazadoPublicaEventoDeReembolso() {
        TurnoRepository turnoRepo = mock(TurnoRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        NotificacionEventosService notificaciones = mock(NotificacionEventosService.class);
        TurnoService service = new TurnoService(turnoRepo, mock(UsuarioService.class),
                mock(ServicioService.class), mock(SucursalService.class),
                mock(ReseniaService.class), notificaciones,
                mock(EmpleadoDiasLaborablesService.class), mock(CierreExcepcionalService.class),
                mock(BloqueoUsuario.class), mock(UsuarioRepository.class));
        service.setPublicadorEventos(publisher);

        when(turnoRepo.actualizarEstadoSiEs(22, List.of(EstadoTurno.PENDIENTE),
                EstadoTurno.PAGO_RECHAZADO)).thenReturn(1);
        when(turnoRepo.findEstadoById(22)).thenReturn(Optional.of(EstadoTurno.PAGO_RECHAZADO));
        when(turnoRepo.findByIdConDetalles(22))
                .thenReturn(Optional.of(turno(EstadoTurno.PAGO_RECHAZADO)));

        service.setearPagoRechazado(22);

        ArgumentCaptor<PagoRechazadoEvent> captor =
                ArgumentCaptor.forClass(PagoRechazadoEvent.class);
        verify(publisher).publishEvent(captor.capture());
        assertEquals(22, captor.getValue().turnoId());
        verify(notificaciones).pagoRechazado(any());
    }

    private Turno turno(EstadoTurno estado) {
        Usuario empleador = new Usuario("Ema", "Pérez", "empleador@example.com", "hash");
        Sucursal sucursal = new Sucursal();
        sucursal.setId(3);
        sucursal.setEmpleador(empleador);
        Servicio servicio = new Servicio();
        servicio.setSucursal(sucursal);
        servicio.setDuracion(30);
        Turno turno = new Turno();
        turno.setId(22);
        turno.setEstado(estado);
        turno.setServicio(servicio);
        turno.setFechaHora(LocalDateTime.now().minusHours(2));
        return turno;
    }
}
