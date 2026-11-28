package com.gg.turnlook.features.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.imagen.ImagenRepository;
import com.gg.turnlook.features.imagen.ImagenService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.dto.EmpleadoAsignacionServicioDTO;
import com.gg.turnlook.features.servicio.dto.ServicioAsignacionesActualizarDTO;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ServicioAsignacionServiceTest {

    private ServicioRepository servicioRepo;
    private SucursalService sucursalService;
    private UsuarioRepository usuarioRepo;
    private ReseniaService reseniaService;
    private EmpleadoDiasLaborablesService diasLaborablesService;
    private CierreExcepcionalService cierreExcepcionalService;
    private ServicioService service;

    private Sucursal sucursal;
    private Usuario empleador;
    private Servicio servicio;

    @BeforeEach
    void setUp() {
        servicioRepo = mock(ServicioRepository.class);
        sucursalService = mock(SucursalService.class);
        usuarioRepo = mock(UsuarioRepository.class);
        reseniaService = mock(ReseniaService.class);
        diasLaborablesService = mock(EmpleadoDiasLaborablesService.class);
        cierreExcepcionalService = mock(CierreExcepcionalService.class);
        service = new ServicioService(servicioRepo, sucursalService, mock(ImagenService.class),
                reseniaService, usuarioRepo, mock(ImagenRepository.class), diasLaborablesService,
                cierreExcepcionalService);

        empleador = usuario(1, "dueno@test.com", "Dueño", "Uno", true);
        sucursal = new Sucursal();
        sucursal.setId(10);
        sucursal.setEmpleador(empleador);
        sucursal.setActivo(true);

        servicio = new Servicio();
        servicio.setId(100);
        servicio.setNombre("Corte");
        servicio.setPrecio(new BigDecimal("1000"));
        servicio.setDuracion(30);
        servicio.setActivo(true);
        servicio.setSucursal(sucursal);
        servicio.setEmpleadosHabilitados(new HashSet<>());
    }

    @Test
    void listarAsignacionesDevuelveEmpleadosDeSucursalConEstadoPersistido() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        Usuario empB = usuario(3, "b@test.com", "Beto", "B", true);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(servicioRepo.findIdsEmpleadosHabilitadosActivos(100)).thenReturn(List.of(2));
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA, empB));

        List<EmpleadoAsignacionServicioDTO> res = service.listarAsignacionesServicio(100, "dueno@test.com");

        assertEquals(2, res.size());
        assertTrue(res.get(0).isAsignado());
        assertFalse(res.get(1).isAsignado());
        assertEquals("Ana", res.get(0).getNombre());
        assertEquals(2, res.get(0).getId());
    }

    @Test
    void actualizarAsignacionesGuardaEstadoFinalParaTodaLaSucursal() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        Usuario empB = usuario(3, "b@test.com", "Beto", "B", true);
        servicio.getEmpleadosHabilitados().add(empA);
        servicio.getEmpleadosHabilitados().add(empB);
        when(servicioRepo.findByIdConAsignaciones(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA, empB));

        ServicioAsignacionesActualizarDTO dto = new ServicioAsignacionesActualizarDTO(List.of(3));
        service.actualizarAsignacionesServicio(100, dto, "dueno@test.com");

        assertEquals(1, servicio.getEmpleadosHabilitados().size());
        assertTrue(servicio.getEmpleadosHabilitados().stream().anyMatch(u -> u.getId().equals(3)));
        verify(servicioRepo).save(servicio);
    }

    @Test
    void actualizarAsignacionesRechazaEmpleadoDeOtraSucursal() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        when(servicioRepo.findByIdConAsignaciones(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA));

        ServicioAsignacionesActualizarDTO dto = new ServicioAsignacionesActualizarDTO(List.of(999));
        assertThrows(ConflictException.class,
                () -> service.actualizarAsignacionesServicio(100, dto, "dueno@test.com"));
        verify(servicioRepo, never()).save(any());
    }

    @Test
    void actualizarAsignacionesRechazaDuplicadosONulos() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        when(servicioRepo.findByIdConAsignaciones(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA));

        assertThrows(BadRequestException.class, () -> service.actualizarAsignacionesServicio(100,
                new ServicioAsignacionesActualizarDTO(Arrays.asList(2, 2)), "dueno@test.com"));
        assertThrows(BadRequestException.class, () -> service.actualizarAsignacionesServicio(100,
                new ServicioAsignacionesActualizarDTO(Arrays.asList(2, null)), "dueno@test.com"));
        verify(servicioRepo, never()).save(any());
    }

    @Test
    void actualizarAsignacionesRechazaEmpleadorAjeno() {
        when(servicioRepo.findByIdConAsignaciones(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "otro@test.com")).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> service.actualizarAsignacionesServicio(100,
                new ServicioAsignacionesActualizarDTO(List.of()), "otro@test.com"));
    }

    @Test
    void listarHabilitadosParaReservaSoloDevuelveAsignadosActivos() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        Usuario empB = usuario(3, "b@test.com", "Beto", "B", true);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(servicioRepo.findIdsEmpleadosHabilitadosActivos(100)).thenReturn(List.of(2));
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA, empB));
        when(diasLaborablesService.empleadosConAlgunDia(10, List.of(2))).thenReturn(Set.of(2));
        when(reseniaService.getPuntuacionesEmpleados(anyList(), anyInt())).thenReturn(Map.of());

        var res = service.listarEmpleadosHabilitadosParaReserva(100);

        assertEquals(1, res.size());
        assertEquals(2, res.get(0).getId());
    }

    @Test
    void listarHabilitadosConFechaSoloDevuelveQuienesTrabajanEseDia() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        Usuario empB = usuario(3, "b@test.com", "Beto", "B", true);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(servicioRepo.findIdsEmpleadosHabilitadosActivos(100)).thenReturn(List.of(2, 3));
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA, empB));
        when(diasLaborablesService.empleadosQueTrabajanElDia(
                10, List.of(2, 3), DayOfWeek.MONDAY)).thenReturn(Set.of(3));
        when(reseniaService.getPuntuacionesEmpleados(anyList(), anyInt())).thenReturn(Map.of());

        var res = service.listarEmpleadosHabilitadosParaReserva(
                100, LocalDate.of(2026, 11, 30));

        assertEquals(1, res.size());
        assertEquals(3, res.getFirst().getId());
    }

    @Test
    void listarHabilitadosConFechaCerradaDevuelveNadie() {
        LocalDate fecha = LocalDate.of(2026, 12, 1);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(cierreExcepcionalService.estaCerrado(10, fecha)).thenReturn(true);

        var res = service.listarEmpleadosHabilitadosParaReserva(100, fecha);

        assertTrue(res.isEmpty());
        verify(servicioRepo, never()).findIdsEmpleadosHabilitadosActivos(100);
        verify(diasLaborablesService, never()).empleadosQueTrabajanElDia(anyInt(), anyList(), any());
    }

    @Test
    void listarHabilitadosDescartaEmpleadosSinDiasLaborables() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(servicioRepo.findIdsEmpleadosHabilitadosActivos(100)).thenReturn(List.of(2));
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA));
        when(diasLaborablesService.empleadosConAlgunDia(10, List.of(2))).thenReturn(Set.of());

        var res = service.listarEmpleadosHabilitadosParaReserva(100);

        assertTrue(res.isEmpty());
        verify(reseniaService, never()).getPuntuacionesEmpleados(anyList(), anyInt());
    }

    @Test
    void nuevoEmpleadoDeSucursalNoQuedaAsignadoAutomaticamente() {
        Usuario empA = usuario(2, "a@test.com", "Ana", "A", true);
        Usuario nuevo = usuario(4, "nuevo@test.com", "Nuevo", "N", true);
        when(servicioRepo.findByIdConSucursalYEmpleador(100)).thenReturn(Optional.of(servicio));
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(servicioRepo.findIdsEmpleadosHabilitadosActivos(100)).thenReturn(List.of(2));
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(empA, nuevo));

        List<EmpleadoAsignacionServicioDTO> res = service.listarAsignacionesServicio(100, "dueno@test.com");

        assertTrue(res.stream().filter(e -> e.getId().equals(2)).findFirst().orElseThrow().isAsignado());
        assertFalse(res.stream().filter(e -> e.getId().equals(4)).findFirst().orElseThrow().isAsignado());
    }

    private Usuario usuario(Integer id, String email, String nombre, String apellido, boolean activo) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail(email);
        u.setNombre(nombre);
        u.setApellido(apellido);
        u.setActivo(activo);
        return u;
    }
}
