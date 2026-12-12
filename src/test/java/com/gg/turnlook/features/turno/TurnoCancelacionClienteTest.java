package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SCRUM-392: cancelacion del turno por el cliente y reglas del empleador. */
class TurnoCancelacionClienteTest {

    private static final String CLIENTE = "cliente@test.com";
    private static final String EMPLEADOR = "empleador@test.com";

    private TurnoRepository turnoRepo;
    private NotificacionEventosService eventos;
    private TurnoService service;

    private Usuario cliente;
    private Usuario otroCliente;
    private Usuario empleador;
    private Sucursal sucursal;
    private Servicio servicio;

    @BeforeEach
    void setUp() {
        turnoRepo = mock(TurnoRepository.class);
        eventos = mock(NotificacionEventosService.class);
        service = new TurnoService(
                turnoRepo,
                mock(UsuarioService.class),
                mock(ServicioService.class),
                mock(SucursalService.class),
                mock(ReseniaService.class),
                eventos,
                mock(EmpleadoDiasLaborablesService.class),
                mock(CierreExcepcionalService.class),
                mock(BloqueoUsuario.class),
                mock(UsuarioRepository.class));

        cliente = usuario(1, CLIENTE);
        otroCliente = usuario(2, "otro@test.com");
        empleador = usuario(3, EMPLEADOR);

        sucursal = new Sucursal();
        sucursal.setId(10);
        sucursal.setEmpleador(empleador);

        servicio = new Servicio();
        servicio.setId(100);
        servicio.setDuracion(30);
        servicio.setPrecio(new BigDecimal("1000"));
        servicio.setSucursal(sucursal);
    }

    @Test
    void clienteCancelaSuTurnoConfirmadoConMasDeSeisHoras() {
        LocalDateTime inicio = LocalDateTime.now().plusHours(7);
        Turno turno = turno(EstadoTurno.CONFIRMADO, inicio, cliente);

        service.cancelarTurno(turno.getId(), CLIENTE);

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        assertNotNull(turno.getFechaModificacionEstado());
        verify(turnoRepo).save(turno);
        verify(eventos).turnoCambioEstado(eq(turno), any(EstadoTurno.class));
    }

    @Test
    void clienteCancelaSuTurnoPendienteConMasDeSeisHoras() {
        Turno turno = turno(EstadoTurno.PENDIENTE, LocalDateTime.now().plusHours(8), cliente);

        service.cancelarTurno(turno.getId(), CLIENTE);

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        verify(turnoRepo).save(turno);
        verify(eventos).turnoCambioEstado(eq(turno), any(EstadoTurno.class));
    }

    @Test
    void clienteCancelaSuTurnoPendienteSinImportarLaAnticipacion() {
        Turno turno = turno(EstadoTurno.PENDIENTE,
                LocalDateTime.now().plusMinutes(30), cliente);

        service.cancelarTurno(turno.getId(), CLIENTE);

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        verify(turnoRepo).save(turno);
        verify(eventos).turnoCambioEstado(eq(turno), any(EstadoTurno.class));
    }

    @Test
    void clienteCancelaSuTurnoPendienteAunqueYaHayaComenzado() {
        Turno turno = turno(EstadoTurno.PENDIENTE,
                LocalDateTime.now().minusMinutes(5), cliente);

        service.cancelarTurno(turno.getId(), CLIENTE);

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        verify(turnoRepo).save(turno);
        verify(eventos).turnoCambioEstado(eq(turno), any(EstadoTurno.class));
    }

    @Test
    void clienteNoPuedeCancelarElTurnoDeOtroUsuario() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, LocalDateTime.now().plusHours(8), otroCliente);

        assertThrows(ForbiddenException.class,
                () -> service.cancelarTurno(turno.getId(), CLIENTE));

        assertEquals(EstadoTurno.CONFIRMADO, turno.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
        verify(eventos, never()).turnoCambioEstado(any(), any());
    }

    @Test
    void clienteNoPuedeCancelarConMenosDeSeisHoras() {
        Turno turno = turno(EstadoTurno.CONFIRMADO,
                LocalDateTime.now().plusHours(5).plusMinutes(59), cliente);

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.cancelarTurno(turno.getId(), CLIENTE));

        assertTrue(error.getMessage().contains("6 horas"));
        assertEquals(EstadoTurno.CONFIRMADO, turno.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
    }

    @Test
    void clientePuedeCancelarJustoPorEncimaDeSeisHoras() {
        Turno turno = turno(EstadoTurno.CONFIRMADO,
                LocalDateTime.now().plusHours(6).plusSeconds(30), cliente);

        assertDoesNotThrow(() -> service.cancelarTurno(turno.getId(), CLIENTE));

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        verify(turnoRepo).save(turno);
    }

    @Test
    void clienteNoPuedeCancelarUnTurnoQueYaComenzo() {
        Turno turno = turno(EstadoTurno.CONFIRMADO,
                LocalDateTime.now().minusMinutes(5), cliente);

        assertThrows(ConflictException.class,
                () -> service.cancelarTurno(turno.getId(), CLIENTE));

        assertEquals(EstadoTurno.CONFIRMADO, turno.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
    }

    @Test
    void clienteNoPuedeCancelarTurnosCerrados() {
        Turno cancelado = turno(1, EstadoTurno.CANCELADO, cliente);
        Turno realizado = turno(2, EstadoTurno.REALIZADO, cliente);
        Turno rechazado = turno(3, EstadoTurno.PAGO_RECHAZADO, cliente);

        assertThrows(ConflictException.class,
                () -> service.cancelarTurno(cancelado.getId(), CLIENTE));
        assertThrows(ConflictException.class,
                () -> service.cancelarTurno(realizado.getId(), CLIENTE));
        assertThrows(ConflictException.class,
                () -> service.cancelarTurno(rechazado.getId(), CLIENTE));

        assertEquals(EstadoTurno.CANCELADO, cancelado.getEstado());
        assertEquals(EstadoTurno.REALIZADO, realizado.getEstado());
        assertEquals(EstadoTurno.PAGO_RECHAZADO, rechazado.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
        verify(eventos, never()).turnoCambioEstado(any(), any());
    }

    @Test
    void empleadorConservaLaCancelacionSinRestriccionDeHoras() {
        Turno turno = turno(EstadoTurno.CONFIRMADO,
                LocalDateTime.now().plusMinutes(30), cliente);

        service.cancelarTurno(turno.getId(), EMPLEADOR);

        assertEquals(EstadoTurno.CANCELADO, turno.getEstado());
        verify(turnoRepo).save(turno);
        verify(eventos).turnoCambioEstado(eq(turno), any(EstadoTurno.class));
    }

    @Test
    void empleadorSigueSinPoderCancelarUnTurnoPendiente() {
        Turno turno = turno(EstadoTurno.PENDIENTE,
                LocalDateTime.now().plusHours(8), cliente);

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.cancelarTurno(turno.getId(), EMPLEADOR));

        assertTrue(error.getMessage().contains("confirmado"));
        assertEquals(EstadoTurno.PENDIENTE, turno.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
    }

    @Test
    void empleadorAjenoNoPuedeCancelarElTurno() {
        Turno turno = turno(EstadoTurno.CONFIRMADO,
                LocalDateTime.now().plusHours(8), cliente);

        assertThrows(ForbiddenException.class,
                () -> service.cancelarTurno(turno.getId(), "ajeno@test.com"));

        assertEquals(EstadoTurno.CONFIRMADO, turno.getEstado());
        verify(turnoRepo, never()).save(any(Turno.class));
    }

    private Turno turno(EstadoTurno estado, LocalDateTime inicio, Usuario titular) {
        return turno(1, estado, inicio, titular);
    }

    private Turno turno(int id, EstadoTurno estado, Usuario titular) {
        return turno(id, estado, LocalDateTime.now().plusHours(8), titular);
    }

    private Turno turno(int id, EstadoTurno estado, LocalDateTime inicio, Usuario titular) {
        Turno turno = new Turno(inicio, titular, usuario(50, "empleado@test.com"), servicio);
        turno.setId(id);
        turno.setEstado(estado);
        turno.setFechaReserva(LocalDateTime.now().minusDays(1));
        when(turnoRepo.findByIdConDetalles(id)).thenReturn(Optional.of(turno));
        return turno;
    }

    private Usuario usuario(int id, String email) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmail(email);
        usuario.setActivo(true);
        return usuario;
    }
}
