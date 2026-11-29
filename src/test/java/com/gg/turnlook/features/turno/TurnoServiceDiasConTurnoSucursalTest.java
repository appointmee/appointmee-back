package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SCRUM-377: el calendario de sucursal solo habilita días con turnos visibles en la agenda. */
class TurnoServiceDiasConTurnoSucursalTest {

    private static final Integer SUCURSAL_ID = 26;
    private static final String EMPLEADOR = "empleador@test.com";

    private TurnoRepository turnoRepo;
    private UsuarioRepository usuarioRepo;
    private EmpleadoDiasLaborablesService diasLaborables;
    private TurnoService service;

    @BeforeEach
    void setUp() {
        turnoRepo = mock(TurnoRepository.class);
        usuarioRepo = mock(UsuarioRepository.class);
        diasLaborables = mock(EmpleadoDiasLaborablesService.class);
        SucursalService sucursalService = mock(SucursalService.class);
        Sucursal sucursal = mock(Sucursal.class);
        when(sucursalService.listarSucursalPorId(SUCURSAL_ID)).thenReturn(sucursal);
        when(sucursalService.esEmpleadorAca(sucursal, EMPLEADOR)).thenReturn(true);

        service = new TurnoService(
                turnoRepo,
                mock(UsuarioService.class),
                mock(ServicioService.class),
                sucursalService,
                mock(ReseniaService.class),
                mock(NotificacionEventosService.class),
                diasLaborables,
                mock(CierreExcepcionalService.class),
                mock(BloqueoUsuario.class),
                usuarioRepo);
    }

    @Test
    void ignoraTurnosDeEmpleadosInactivosYDeDiasQueNoTrabajan() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        LocalDate miercoles = LocalDate.of(2026, 12, 2);
        activos(9);
        when(diasLaborables.empleadosQueTrabajanElDia(SUCURSAL_ID, Set.of(9), DayOfWeek.TUESDAY))
                .thenReturn(Set.of(9));
        when(diasLaborables.empleadosQueTrabajanElDia(SUCURSAL_ID, Set.of(9), DayOfWeek.WEDNESDAY))
                .thenReturn(Set.of());
        List<Turno> turnos = List.of(
                turno(1, martes, EstadoTurno.CONFIRMADO, 9),
                turno(2, miercoles, EstadoTurno.CONFIRMADO, 9),
                turno(3, martes, EstadoTurno.CONFIRMADO, 99));
        when(turnoRepo.findAgendaSucursalPorDia(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(turnos);

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, miercoles, EstadoTurno.CONFIRMADO);

        assertEquals(List.of(martes), fechas);
        verify(turnoRepo, never()).findDiasConTurnoSucursal(any(), any(), any(), any());
    }

    @Test
    void noHabilitaFechasSiNingunEmpleadoActivoTrabajaEseDia() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        activos(9);
        when(diasLaborables.empleadosQueTrabajanElDia(SUCURSAL_ID, Set.of(9), DayOfWeek.TUESDAY))
                .thenReturn(Set.of());
        List<Turno> turnos = List.of(turno(1, martes, EstadoTurno.CONFIRMADO, 9));
        when(turnoRepo.findAgendaSucursalPorDia(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(turnos);

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, martes, EstadoTurno.CONFIRMADO);

        assertTrue(fechas.isEmpty());
    }

    @Test
    void elFiltroDeEstadoLlegaALaConsultaDeTurnos() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        activos(9);
        when(diasLaborables.empleadosQueTrabajanElDia(eq(SUCURSAL_ID), anyCollection(), eq(DayOfWeek.TUESDAY)))
                .thenReturn(Set.of(9));
        List<Turno> turnos = List.of(turno(1, martes, EstadoTurno.CANCELADO, 9));
        when(turnoRepo.findAgendaSucursalPorDia(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CANCELADO)))
                .thenReturn(turnos);

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, martes, EstadoTurno.CANCELADO);

        assertEquals(List.of(martes), fechas);
        verify(turnoRepo).findAgendaSucursalPorDia(
                eq(SUCURSAL_ID), eq(martes.atStartOfDay()), eq(martes.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CANCELADO));
    }

    private void activos(int... ids) {
        List<Usuario> usuarios = new java.util.ArrayList<>();
        for (int id : ids) {
            Usuario usuario = mock(Usuario.class);
            when(usuario.getId()).thenReturn(id);
            usuarios.add(usuario);
        }
        when(usuarioRepo.findActivosBySucursalId(SUCURSAL_ID)).thenReturn(usuarios);
    }

    private Turno turno(int id, LocalDate fecha, EstadoTurno estado, Integer empleadoId) {
        Turno turno = new Turno();
        turno.setId(id);
        turno.setFechaHora(fecha.atTime(9, 0));
        turno.setFechaReserva(fecha.atTime(8, 0).minusDays(1));
        turno.setEstado(estado);
        Servicio servicio = new Servicio();
        servicio.setNombre("Corte");
        servicio.setDuracion(45);
        turno.setServicio(servicio);
        Usuario empleado = mock(Usuario.class);
        when(empleado.getId()).thenReturn(empleadoId);
        turno.setEmpleado(empleado);
        Usuario cliente = mock(Usuario.class);
        when(cliente.getId()).thenReturn(1);
        turno.setCliente(cliente);
        return turno;
    }
}
