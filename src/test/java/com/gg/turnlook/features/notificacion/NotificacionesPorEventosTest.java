package com.gg.turnlook.features.notificacion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleador;
import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleadorRepository;
import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleadorService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;
import com.gg.turnlook.features.turno.TurnoService;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Verifica disparadores de notificaciones en el modelo de 3 categorias. */
class NotificacionesPorEventosTest {

    private final NotificacionEventosService eventos = mock(NotificacionEventosService.class);

    @Test
    void reservaPendienteNoDisparaNotificacionDeTurno() {
        TurnoRepository turnoRepo = mock(TurnoRepository.class);
        UsuarioService usuarioService = mock(UsuarioService.class);
        ServicioService servicioService = mock(ServicioService.class);
        SucursalService sucursalService = mock(SucursalService.class);
        ReseniaService reseniaService = mock(ReseniaService.class);
        EmpleadoDiasLaborablesService diasLaborablesService = mock(EmpleadoDiasLaborablesService.class);
        TurnoService service = new TurnoService(turnoRepo, usuarioService, servicioService,
                sucursalService, reseniaService, eventos, diasLaborablesService,
                mock(com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService.class),
                mock(com.gg.turnlook.auth.BloqueoUsuario.class),
                mock(com.gg.turnlook.features.usuario.UsuarioRepository.class));

        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        Rol rol = new Rol();
        rol.setRol(ERol.EMPLEADO);
        empleado.setRoles(Set.of(rol));

        Servicio servicio = mock(Servicio.class);
        Sucursal sucursal = mock(Sucursal.class);
        when(servicio.getId()).thenReturn(3);
        when(servicio.getSucursal()).thenReturn(sucursal);
        when(servicio.getDuracion()).thenReturn(30);
        when(sucursal.abreElDia(any())).thenReturn(true);
        when(sucursal.getHoraApertura()).thenReturn(LocalTime.of(9, 0));
        when(sucursal.getHoraCierre()).thenReturn(LocalTime.of(18, 0));
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(usuarioService.listarUsuarioPorEmail("cliente@example.com")).thenReturn(cliente);
        when(servicioService.listarServicioPorId(3)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@example.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(3, 2)).thenReturn(true);
        when(diasLaborablesService.trabajaElDia(any(), eq(2), any())).thenReturn(true);
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), anyCollection())).thenReturn(List.of());

        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setFechaHora(LocalDate.now().plusDays(1).atTime(10, 0));
        dto.setEmpleadoId(2);
        dto.setServicioId(3);

        assertDoesNotThrow(() -> service.registrarTurno(dto, "cliente@example.com"));

        verify(turnoRepo).save(any(Turno.class));
        verify(eventos, never()).turnoCambioEstado(any(), any());
    }

    @Test
    void pagoAprobadoNotificaSoloCuandoElEstadoCambiaAConfirmado() {
        TurnoRepository turnoRepo = mock(TurnoRepository.class);
        TurnoService service = new TurnoService(turnoRepo, mock(UsuarioService.class),
                mock(ServicioService.class), mock(SucursalService.class),
                mock(ReseniaService.class), eventos,
                mock(EmpleadoDiasLaborablesService.class),
                mock(com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService.class),
                mock(com.gg.turnlook.auth.BloqueoUsuario.class),
                mock(com.gg.turnlook.features.usuario.UsuarioRepository.class));
        Turno turno = turno(1, 2);
        turno.setId(41);
        turno.setEstado(EstadoTurno.CONFIRMADO);

        when(turnoRepo.actualizarEstadoSiEs(eq(41), anyCollection(), eq(EstadoTurno.CONFIRMADO))).thenReturn(1);
        when(turnoRepo.findEstadoById(41)).thenReturn(Optional.of(EstadoTurno.CONFIRMADO));
        when(turnoRepo.findByIdConDetalles(41)).thenReturn(Optional.of(turno));

        assertEquals(EstadoTurno.CONFIRMADO, service.setearPagoAprobado(41));
        verify(eventos).turnoCambioEstado(any(Turno.class), eq(null), eq(EstadoTurno.CONFIRMADO));

        when(turnoRepo.actualizarEstadoSiEs(eq(41), anyCollection(), eq(EstadoTurno.CONFIRMADO))).thenReturn(0);
        when(turnoRepo.findEstadoById(41)).thenReturn(Optional.of(EstadoTurno.CONFIRMADO));
        service.setearPagoAprobado(41);
        verify(eventos, times(1)).turnoCambioEstado(any(Turno.class), eq(null), eq(EstadoTurno.CONFIRMADO));
    }

    @Test
    void aprobarSolicitudPropagaUnFalloDePersistenciaDeLaNotificacion() {
        SolicitudEmpleadorRepository repo = mock(SolicitudEmpleadorRepository.class);
        UsuarioService usuarioService = mock(UsuarioService.class);
        RolService rolService = mock(RolService.class);
        NotificacionService notificacionService = mock(NotificacionService.class);
        NotificacionEventosService generador = new NotificacionEventosService(notificacionService);
        SolicitudEmpleadorService service = new SolicitudEmpleadorService(repo, usuarioService, rolService, generador);

        SolicitudEmpleador solicitud = new SolicitudEmpleador("Motivo", usuario(5, "s@example.com"));
        solicitud.setId(9);
        solicitud.setEstado(EstadoSolicitud.PENDIENTE);
        when(repo.findParaResolver(9)).thenReturn(Optional.of(solicitud));
        when(rolService.listarPorRol(ERol.EMPLEADOR)).thenReturn(new Rol());
        doThrow(new RuntimeException("fallo")).when(notificacionService)
                .registrarSiNoExiste(any(Usuario.class), any(), anyString(), anyString(), any(), any(), any(), anyString());

        assertThrows(RuntimeException.class, () -> service.aprobarSolicitud(9));

        assertEquals(EstadoSolicitud.APROBADA, solicitud.getEstado());
        verify(repo).save(solicitud);
    }

    @Test
    void solicitudRechazadaDisparaEventoResuelto() {
        SolicitudEmpleadorRepository repo = mock(SolicitudEmpleadorRepository.class);
        SolicitudEmpleadorService service = new SolicitudEmpleadorService(
                repo, mock(UsuarioService.class), mock(RolService.class), eventos);

        SolicitudEmpleador solicitud = new SolicitudEmpleador("Motivo", usuario(5, "s@example.com"));
        solicitud.setId(9);
        solicitud.setEstado(EstadoSolicitud.PENDIENTE);
        when(repo.findParaResolver(9)).thenReturn(Optional.of(solicitud));

        service.rechazarSolicitud(9);

        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstado());
        verify(eventos).solicitudResuelta(solicitud, false);
        verify(eventos, never()).solicitudResuelta(solicitud, true);
    }

    private Usuario usuario(Integer id, String email) {
        Usuario usuario = new Usuario("Ana", "Apellido", email, "hash");
        usuario.setId(id);
        return usuario;
    }

    private Turno turno(Integer clienteId, Integer empleadoId) {
        Turno turno = new Turno();
        turno.setCliente(usuario(clienteId, "cliente@example.com"));
        turno.setEmpleado(usuario(empleadoId, "empleado@example.com"));
        turno.setEstado(EstadoTurno.PENDIENTE);
        return turno;
    }
}
