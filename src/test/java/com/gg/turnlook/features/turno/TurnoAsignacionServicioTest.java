package com.gg.turnlook.features.turno;

import com.gg.turnlook.auth.BloqueoUsuario;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import com.gg.turnlook.features.turno.dto.TurnoResponseDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TurnoAsignacionServicioTest {

    private TurnoRepository turnoRepo;
    private BloqueoUsuario bloqueoUsuario;
    private UsuarioService usuarioService;
    private ServicioService servicioService;
    private SucursalService sucursalService;
    private EmpleadoDiasLaborablesService diasLaborablesService;
    private CierreExcepcionalService cierreExcepcionalService;
    private com.gg.turnlook.features.usuario.UsuarioRepository usuarioRepository;
    private TurnoService turnoService;

    private Usuario cliente;
    private Usuario empleado;
    private Sucursal sucursal;
    private Servicio servicio;

    @BeforeEach
    void setUp() {
        turnoRepo = mock(TurnoRepository.class);
        bloqueoUsuario = mock(BloqueoUsuario.class);
        usuarioService = mock(UsuarioService.class);
        servicioService = mock(ServicioService.class);
        sucursalService = mock(SucursalService.class);
        diasLaborablesService = mock(EmpleadoDiasLaborablesService.class);
        cierreExcepcionalService = mock(CierreExcepcionalService.class);
        usuarioRepository = mock(com.gg.turnlook.features.usuario.UsuarioRepository.class);
        turnoService = new TurnoService(turnoRepo, usuarioService, servicioService, sucursalService,
                mock(ReseniaService.class), mock(NotificacionEventosService.class),
                diasLaborablesService, cierreExcepcionalService, bloqueoUsuario, usuarioRepository);

        cliente = usuario(1, "cliente@test.com", true);
        empleado = usuario(2, "empleado@test.com", true);
        Rol rolEmpleado = new Rol();
        rolEmpleado.setRol(ERol.EMPLEADO);
        empleado.setRoles(new java.util.HashSet<>(List.of(rolEmpleado)));
        sucursal = new Sucursal();
        sucursal.setId(10);
        sucursal.setActivo(true);
        sucursal.setHoraApertura(java.time.LocalTime.of(9, 0));
        sucursal.setHoraCierre(java.time.LocalTime.of(18, 0));
        sucursal.setDiasApertura(new java.util.HashSet<>(List.of(java.time.DayOfWeek.MONDAY)));

        servicio = new Servicio();
        servicio.setId(100);
        servicio.setActivo(true);
        servicio.setDuracion(30);
        servicio.setPrecio(new BigDecimal("1000"));
        servicio.setSucursal(sucursal);
    }

    @Test
    void registrarTurnoRechazaEmpleadoNoAsignadoAlServicio() {
        LocalDateTime fecha = proximoLunes(10, 0);
        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setEmpleadoId(2);
        dto.setServicioId(100);
        dto.setFechaHora(fecha);

        when(usuarioService.listarUsuarioPorEmail("cliente@test.com")).thenReturn(cliente);
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(false);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> turnoService.registrarTurno(dto, "cliente@test.com"));
        assertTrue(ex.getMessage().toLowerCase().contains("habilitado"), "msg=" + ex.getMessage());
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void disponibilidadRechazaEmpleadoNoAsignadoAlServicio() {
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(false);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> turnoService.verDisponibilidad(2, 100));
        assertTrue(ex.getMessage().toLowerCase().contains("habilitado"));
        verify(turnoRepo, never()).findDisponibilidadPorEmpleado(any(), any(), any(), any());
    }

    @Test
    void registrarTurnoRechazaDiaEnQueElEmpleadoNoTrabaja() {
        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setEmpleadoId(2);
        dto.setServicioId(100);
        dto.setFechaHora(proximoLunes(10, 0));

        when(usuarioService.listarUsuarioPorEmail("cliente@test.com")).thenReturn(cliente);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.trabajaElDia(10, 2, DayOfWeek.MONDAY)).thenReturn(false);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> turnoService.registrarTurno(dto, "cliente@test.com"));

        assertTrue(ex.getMessage().toLowerCase().contains("trabaja"), "msg=" + ex.getMessage());
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void registrarTurnoRespetaAsignacionYDiaLaborable() {
        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setEmpleadoId(2);
        dto.setServicioId(100);
        dto.setFechaHora(proximoLunes(10, 0));

        when(usuarioService.listarUsuarioPorEmail("cliente@test.com")).thenReturn(cliente);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.trabajaElDia(10, 2, DayOfWeek.MONDAY)).thenReturn(true);
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), any()))
                .thenReturn(List.of());

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto, "cliente@test.com"));
        verify(turnoRepo).save(any(Turno.class));
    }

    @Test
    void registrarTurnoRechazaSucursalCerradaEsaFecha() {
        LocalDateTime fecha = proximoLunes(10, 0);
        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setEmpleadoId(2);
        dto.setServicioId(100);
        dto.setFechaHora(fecha);

        when(usuarioService.listarUsuarioPorEmail("cliente@test.com")).thenReturn(cliente);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(cierreExcepcionalService.estaCerrado(10, fecha.toLocalDate())).thenReturn(true);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> turnoService.registrarTurno(dto, "cliente@test.com"));

        assertTrue(ex.getMessage().toLowerCase().contains("cerrada"), "msg=" + ex.getMessage());
        verify(diasLaborablesService, never()).trabajaElDia(anyInt(), anyInt(), any());
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void disponibilidadNoMuestraHorariosEnFechaCerrada() {
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.diasLaborables(10, 2)).thenReturn(Set.of(DayOfWeek.MONDAY));
        when(cierreExcepcionalService.fechasCerradas(eq(10), any(), any()))
                .thenReturn(Set.of(LocalDate.now()));
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), any()))
                .thenReturn(List.of());

        var disponibilidad = turnoService.verDisponibilidad(2, 100);

        assertEquals(21, disponibilidad.size());
        assertTrue(disponibilidad.getFirst().getHorarios().isEmpty());
        assertTrue(disponibilidad.stream()
                .filter(d -> d.getFecha().getDayOfWeek() == DayOfWeek.MONDAY)
                .anyMatch(d -> !d.getHorarios().isEmpty()));
        verify(cierreExcepcionalService, times(1)).fechasCerradas(eq(10), any(), any());
    }

    @Test
    void disponibilidadNoMuestraHorariosEnDiasQueElEmpleadoNoTrabaja() {
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.diasLaborables(10, 2)).thenReturn(Set.of(DayOfWeek.TUESDAY));
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), any()))
                .thenReturn(List.of());

        var disponibilidad = turnoService.verDisponibilidad(2, 100);

        assertEquals(21, disponibilidad.size());
        assertTrue(disponibilidad.stream().allMatch(d -> d.getHorarios().isEmpty()));
    }

    @Test
    void disponibilidadMuestraHorariosSoloEnDiasLaborablesDelEmpleado() {
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.diasLaborables(10, 2)).thenReturn(Set.of(DayOfWeek.MONDAY));
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), any()))
                .thenReturn(List.of());

        var disponibilidad = turnoService.verDisponibilidad(2, 100);

        assertTrue(disponibilidad.stream()
                .filter(d -> d.getFecha().getDayOfWeek() == DayOfWeek.MONDAY)
                .anyMatch(d -> !d.getHorarios().isEmpty()));
        assertTrue(disponibilidad.stream()
                .filter(d -> d.getFecha().getDayOfWeek() != DayOfWeek.MONDAY)
                .allMatch(d -> d.getHorarios().isEmpty()));
    }

    @Test
    void desasignarNoImpideConsultarDetalleDeTurnoExistente() {
        Turno turno = new Turno();
        turno.setId(55);
        turno.setEstado(EstadoTurno.CONFIRMADO);
        turno.setFechaHora(proximoLunes(10, 0));
        turno.setFechaReserva(LocalDateTime.now().minusDays(1));
        turno.setCliente(cliente);
        turno.setEmpleado(empleado);
        turno.setServicio(servicio);

        when(turnoRepo.findByIdConDetalles(55)).thenReturn(Optional.of(turno));
        when(sucursalService.empleadoPertenece(10, 2)).thenReturn(true);
        // No se stubbea empleadoHabilitadoParaServicio: no debe ser llamado para consultar detalle

        TurnoResponseDTO dto = turnoService.verDetalleTurnoPorSucursal(55, "empleado@test.com");

        assertNotNull(dto);
        assertEquals(55, dto.getId());
        assertEquals(100, dto.getServicio().getId());
        assertEquals(2, dto.getEmpleado().getId());
        assertEquals(EstadoTurno.CONFIRMADO, dto.getEstadoTurno());
        verify(servicioService, never()).empleadoHabilitadoParaServicio(anyInt(), anyInt());
    }

    private Usuario usuario(Integer id, String email, boolean activo) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail(email);
        u.setActivo(activo);
        return u;
    }

    private LocalDateTime proximoLunes(int hour, int min) {
        LocalDate d = LocalDate.now().plusDays(1);
        while (d.getDayOfWeek() != java.time.DayOfWeek.MONDAY) d = d.plusDays(1);
        return d.atTime(hour, min);
    }
}
