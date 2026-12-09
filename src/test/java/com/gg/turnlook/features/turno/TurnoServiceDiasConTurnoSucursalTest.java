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
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.dto.AgendaSucursalDiaDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SCRUM-377 / SCRUM-390: días de agenda habilitados según empleados actuales o pasados. */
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
        when(turnoRepo.findTurnosActualesParaDias(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(List.of(
                        fila(martes, 9),
                        fila(miercoles, 9),
                        fila(martes, 99)));

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, miercoles, EstadoTurno.CONFIRMADO);

        assertEquals(List.of(martes), fechas);
        verify(turnoRepo, never()).findDiasConTurnoSucursal(any(), any(), any(), any());
        verify(turnoRepo, never()).findDiasConTurnoSucursalPasados(any(), any(), any(), any());
    }

    @Test
    void noHabilitaFechasSiNingunEmpleadoActivoTrabajaEseDia() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        activos(9);
        when(diasLaborables.empleadosQueTrabajanElDia(SUCURSAL_ID, Set.of(9), DayOfWeek.TUESDAY))
                .thenReturn(Set.of());
        when(turnoRepo.findTurnosActualesParaDias(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(List.<Object[]>of(fila(martes, 9)));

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
        when(turnoRepo.findTurnosActualesParaDias(
                eq(SUCURSAL_ID), any(), any(), eq(EstadoTurno.CANCELADO)))
                .thenReturn(List.<Object[]>of(fila(martes, 9)));

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, martes, EstadoTurno.CANCELADO);

        assertEquals(List.of(martes), fechas);
        verify(turnoRepo).findTurnosActualesParaDias(
                eq(SUCURSAL_ID), eq(martes.atStartOfDay()), eq(martes.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CANCELADO));
    }

    @Test
    void losDiasPasadosNoDependenDeEmpleadosActivosNiDeDiasLaborables() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        LocalDate jueves = LocalDate.of(2026, 12, 3);
        when(turnoRepo.findDiasConTurnoSucursalPasados(
                eq(SUCURSAL_ID), eq(martes.atStartOfDay()), eq(jueves.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.REALIZADO)))
                .thenReturn(List.of(martes, jueves));

        List<LocalDate> fechas = service.listarDiasConTurnoSucursal(
                SUCURSAL_ID, EMPLEADOR, martes, jueves, EstadoTurno.REALIZADO,
                FiltroEmpleadosAgenda.PASADOS);

        assertEquals(List.of(martes, jueves), fechas);
        verify(usuarioRepo, never()).findActivosBySucursalId(any());
        verify(diasLaborables, never()).empleadosQueTrabajanElDia(any(), any(), any());
        verify(turnoRepo, never()).findTurnosActualesParaDias(any(), any(), any(), any());
    }

    @Test
    void laAgendaPasadaSoloIncluyeColumnasDeEmpleadosConTurnosVisibles() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        List<Turno> turnos = List.of(
                turno(1, martes, EstadoTurno.REALIZADO, 9),
                turno(2, martes, EstadoTurno.REALIZADO, 9),
                turno(3, martes, EstadoTurno.REALIZADO, 10));
        when(turnoRepo.findAgendaSucursalPorDiaPasados(
                eq(SUCURSAL_ID), eq(martes.atStartOfDay()), eq(martes.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.REALIZADO)))
                .thenReturn(turnos);

        AgendaSucursalDiaDTO agenda = service.listarAgendaSucursalDiaEmpleados(
                SUCURSAL_ID, EMPLEADOR, martes, EstadoTurno.REALIZADO,
                FiltroEmpleadosAgenda.PASADOS);

        assertEquals(List.of(9, 10), agenda.getEmpleados().stream()
                .map(empleado -> empleado.getId()).toList());
        // El turno 1 y el 2 se superponen para el mismo empleado: la agenda
        // conserva el más reciente, pero la columna del empleado no se duplica.
        assertEquals(List.of(2, 3), agenda.getTurnos().stream()
                .map(turno -> turno.getId()).toList());
    }

    @Test
    void laAgendaActualMantieneLasColumnasDeEmpleadosQueTrabajanAunqueNoTenganTurnos() {
        LocalDate martes = LocalDate.of(2026, 12, 1);
        List<Turno> turnos = List.of(turno(1, martes, EstadoTurno.CONFIRMADO, 9));
        activos(9, 10);
        when(diasLaborables.empleadosQueTrabajanElDia(SUCURSAL_ID, Set.of(9, 10), DayOfWeek.TUESDAY))
                .thenReturn(Set.of(9));
        when(turnoRepo.findAgendaSucursalPorDiaActuales(
                eq(SUCURSAL_ID), eq(martes.atStartOfDay()), eq(martes.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(turnos);

        AgendaSucursalDiaDTO agenda = service.listarAgendaSucursalDiaEmpleados(
                SUCURSAL_ID, EMPLEADOR, martes, EstadoTurno.CONFIRMADO);

        assertEquals(List.of(9), agenda.getEmpleados().stream()
                .map(empleado -> empleado.getId()).toList());
        assertEquals(List.of(1), agenda.getTurnos().stream()
                .map(turno -> turno.getId()).toList());
    }

    private Object[] fila(LocalDate fecha, Integer empleadoId) {
        return new Object[]{fecha.atTime(9, 0), empleadoId};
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
        when(empleado.getNombre()).thenReturn("Empleado " + empleadoId);
        when(empleado.getApellido()).thenReturn("Apellido");
        turno.setEmpleado(empleado);
        Usuario cliente = mock(Usuario.class);
        when(cliente.getId()).thenReturn(1);
        when(cliente.getNombre()).thenReturn("Cliente");
        when(cliente.getApellido()).thenReturn("Apellido");
        turno.setCliente(cliente);
        return turno;
    }
}
