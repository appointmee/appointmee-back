package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import com.gg.turnlook.features.turno.dto.TurnoAgendaDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SCRUM-377: el backend no debe devolver turnos superpuestos en una misma agenda. */
class TurnoServiceAgendaSuperposicionesTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 12, 1);
    private static final Integer SUCURSAL_ID = 26;
    private static final String CLIENTE_EMAIL = "cliente@test.com";
    private static final String EMPLEADO_EMAIL = "empleado@test.com";
    private static final String EMPLEADOR_EMAIL = "empleador@test.com";
    private static final String CREADO_PRIMERO = "2026-11-29T10:00:00";
    private static final String CREADO_DESPUES = "2026-11-29T10:05:00";
    private static final String CREADO_ULTIMO = "2026-11-29T10:10:00";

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
        when(sucursalService.enSucursal(EMPLEADO_EMAIL, sucursal)).thenReturn(true);
        when(sucursalService.esEmpleadorAca(sucursal, EMPLEADOR_EMAIL)).thenReturn(true);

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
    void dosTurnosConHorarioIdenticoConservaElMasReciente() {
        Turno viejo = turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9);
        Turno nuevo = turno(2, "2026-12-01T10:00:00", 60, CREADO_DESPUES, 5, 9);
        agendaCliente(viejo, nuevo);

        List<TurnoAgendaDTO> resultado = agendaCliente();

        assertEquals(List.of(2), ids(resultado));
        assertEquals(LocalDateTime.parse("2026-12-01T10:00:00"), resultado.get(0).getFechaHora());
        assertEquals(60, resultado.get(0).getDuracionMinutos());
        assertEquals(EstadoTurno.CONFIRMADO, resultado.get(0).getEstadoTurno());
    }

    @Test
    void superposicionParcialConservaElMasReciente() {
        agendaCliente(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 5, 9));

        assertEquals(List.of(2), ids(agendaCliente()));
    }

    @Test
    void turnoContenidoDentroDeOtroConservaElMasReciente() {
        agendaCliente(
                turno(1, "2026-12-01T10:00:00", 120, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T11:00:00", 30, CREADO_DESPUES, 5, 9));

        assertEquals(List.of(2), ids(agendaCliente()));
    }

    @Test
    void turnosConsecutivosSinSuperposicionSeConservanAmbos() {
        agendaCliente(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T11:00:00", 60, CREADO_DESPUES, 5, 9));

        assertEquals(List.of(1, 2), ids(agendaCliente()));
    }

    @Test
    void tresTurnosConSuperposicionEncadenadaConservanSoloElUltimo() {
        agendaCliente(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 5, 9),
                turno(3, "2026-12-01T11:00:00", 60, CREADO_ULTIMO, 5, 9));

        assertEquals(List.of(3), ids(agendaCliente()));
    }

    @Test
    void igualFechaDeCreacionDesempataPorId() {
        agendaCliente(
                turno(9, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9));

        List<TurnoAgendaDTO> resultado = agendaCliente();
        assertEquals(List.of(9), ids(resultado));
        assertNotEquals(1, resultado.get(0).getId());
    }

    @Test
    void misTurnosSoloComparaTurnosDelMismoCliente() {
        agendaCliente(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 5, 9),
                turno(3, "2026-12-01T10:00:00", 60, CREADO_DESPUES, 6, 9));

        assertEquals(List.of(2, 3), ids(agendaCliente()));
    }

    @Test
    void turnosAsignadosSoloComparaTurnosDelMismoEmpleado() {
        agendaEmpleado(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 5, 9),
                turno(3, "2026-12-01T10:00:00", 60, CREADO_DESPUES, 5, 10));

        assertEquals(List.of(2, 3), ids(agendaEmpleado()));
    }

    @Test
    void historialConservaSoloElUltimoTurnoDelMismoEmpleado() {
        agendaSucursal(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 6, 9));

        assertEquals(List.of(2), ids(agendaSucursal()));
    }

    @Test
    void historialNoDescartaTurnosSuperpuestosDeEmpleadosDistintos() {
        agendaSucursal(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:00:00", 60, CREADO_DESPUES, 6, 10));

        assertEquals(List.of(1, 2), ids(agendaSucursal()));
    }

    @Test
    void historialAplicaLaReglaIndependientementePorEmpleado() {
        agendaSucursal(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 6, 9),
                turno(3, "2026-12-01T12:00:00", 60, CREADO_PRIMERO, 7, 10),
                turno(4, "2026-12-01T12:00:00", 60, CREADO_DESPUES, 8, 10),
                turno(5, "2026-12-01T14:00:00", 60, CREADO_PRIMERO, 9, 11));

        assertEquals(List.of(2, 4, 5), ids(agendaSucursal()));
    }

    @Test
    void historialConSuperposicionEncadenadaNoAfectaAOtrosEmpleados() {
        agendaSucursal(
                turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9),
                turno(2, "2026-12-01T10:30:00", 60, CREADO_DESPUES, 6, 9),
                turno(3, "2026-12-01T11:00:00", 60, CREADO_ULTIMO, 7, 9),
                turno(4, "2026-12-01T10:30:00", 60, CREADO_PRIMERO, 8, 10));

        assertEquals(List.of(3, 4), ids(agendaSucursal()));
    }

    @Test
    void elFiltroDeEstadoSigueLlegandoAlRepositorio() {
        Turno cancelado = turno(1, "2026-12-01T10:00:00", 60, CREADO_PRIMERO, 5, 9);
        cancelado.setEstado(EstadoTurno.CANCELADO);
        when(turnoRepo.findAgendaClientePorDia(
                eq(CLIENTE_EMAIL), eq(FECHA.atStartOfDay()), eq(FECHA.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CANCELADO)))
                .thenReturn(List.of(cancelado));

        List<TurnoAgendaDTO> resultado = service.listarAgendaClientePorDia(
                CLIENTE_EMAIL, FECHA, EstadoTurno.CANCELADO);

        assertEquals(List.of(1), ids(resultado));
        assertEquals(EstadoTurno.CANCELADO, resultado.get(0).getEstadoTurno());
        verify(turnoRepo).findAgendaClientePorDia(
                CLIENTE_EMAIL, FECHA.atStartOfDay(), FECHA.plusDays(1).atStartOfDay(),
                EstadoTurno.CANCELADO);
    }

    @Test
    void turnosNoSuperpuestosConservanSuHorarioYDuracion() {
        Turno primero = turno(1, "2026-12-01T10:00:00", 45, CREADO_PRIMERO, 5, 9);
        Turno segundo = turno(2, "2026-12-01T11:15:00", 90, CREADO_DESPUES, 5, 9);
        agendaCliente(primero, segundo);

        List<TurnoAgendaDTO> resultado = agendaCliente();

        assertEquals(List.of(1, 2), ids(resultado));
        assertEquals(45, resultado.get(0).getDuracionMinutos());
        assertEquals(LocalDateTime.parse("2026-12-01T11:15:00"), resultado.get(1).getFechaHora());
        assertEquals(90, resultado.get(1).getDuracionMinutos());
    }

    private void agendaCliente(Turno... turnos) {
        when(turnoRepo.findAgendaClientePorDia(
                eq(CLIENTE_EMAIL), eq(FECHA.atStartOfDay()), eq(FECHA.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(List.of(turnos));
    }

    private List<TurnoAgendaDTO> agendaCliente() {
        return service.listarAgendaClientePorDia(CLIENTE_EMAIL, FECHA, EstadoTurno.CONFIRMADO);
    }

    private void agendaEmpleado(Turno... turnos) {
        when(turnoRepo.findAgendaEmpleadoSucursalPorDia(
                eq(EMPLEADO_EMAIL), eq(SUCURSAL_ID), eq(FECHA.atStartOfDay()),
                eq(FECHA.plusDays(1).atStartOfDay()), eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(List.of(turnos));
    }

    private List<TurnoAgendaDTO> agendaEmpleado() {
        return service.listarAgendaEmpleadoSucursalPorDia(
                SUCURSAL_ID, EMPLEADO_EMAIL, FECHA, EstadoTurno.CONFIRMADO);
    }

    private void agendaSucursal(Turno... turnos) {
        when(turnoRepo.findAgendaSucursalPorDiaActuales(
                eq(SUCURSAL_ID), eq(FECHA.atStartOfDay()), eq(FECHA.plusDays(1).atStartOfDay()),
                eq(EstadoTurno.CONFIRMADO)))
                .thenReturn(List.of(turnos));
        when(usuarioRepo.findActivosBySucursalId(SUCURSAL_ID)).thenReturn(List.of());
        when(diasLaborables.empleadosQueTrabajanElDia(eq(SUCURSAL_ID), anyCollection(), any()))
                .thenReturn(Set.of());
    }

    private List<TurnoAgendaDTO> agendaSucursal() {
        return service.listarAgendaSucursalDiaEmpleados(
                SUCURSAL_ID, EMPLEADOR_EMAIL, FECHA, EstadoTurno.CONFIRMADO).getTurnos();
    }

    private static List<Integer> ids(List<TurnoAgendaDTO> turnos) {
        return turnos.stream().map(TurnoAgendaDTO::getId).toList();
    }

    private static Turno turno(int id, String inicio, int duracion, String creacion,
                               int clienteId, int empleadoId) {
        Turno turno = new Turno();
        turno.setId(id);
        turno.setFechaHora(LocalDateTime.parse(inicio));
        turno.setFechaReserva(LocalDateTime.parse(creacion));
        turno.setEstado(EstadoTurno.CONFIRMADO);
        Servicio servicio = new Servicio();
        servicio.setNombre("Corte");
        servicio.setDuracion(duracion);
        turno.setServicio(servicio);
        turno.setCliente(usuario(clienteId, "Luis", "Gómez"));
        turno.setEmpleado(usuario(empleadoId, "Ana", "Pérez"));
        return turno;
    }

    private static Usuario usuario(int id, String nombre, String apellido) {
        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(id);
        when(usuario.getNombre()).thenReturn(nombre);
        when(usuario.getApellido()).thenReturn(apellido);
        return usuario;
    }
}
