package com.gg.turnlook.features.sucursal.diaslaborables;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.EmpleadoDiasLaborablesActualizarDTO;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.EmpleadoDiasLaborablesDTO;
import com.gg.turnlook.features.sucursal.diaslaborables.dto.SucursalDiasLaborablesActualizarDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EmpleadoDiasLaborablesServiceTest {

    private EmpleadoDiasLaborablesRepository repo;
    private SucursalService sucursalService;
    private UsuarioRepository usuarioRepo;
    private EmpleadoDiasLaborablesService service;

    private Sucursal sucursal;
    private Usuario juan;
    private Usuario pedro;

    @BeforeEach
    void setUp() {
        repo = mock(EmpleadoDiasLaborablesRepository.class);
        sucursalService = mock(SucursalService.class);
        usuarioRepo = mock(UsuarioRepository.class);
        service = new EmpleadoDiasLaborablesService(repo, sucursalService, usuarioRepo);

        sucursal = new Sucursal();
        sucursal.setId(10);
        sucursal.setDiasAperturaPorNombre(Set.of(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY));

        juan = usuario(2, "juan@test.com");
        pedro = usuario(3, "pedro@test.com");

        when(sucursalService.listarSucursalPorId(10)).thenReturn(sucursal);
        when(sucursalService.esEmpleadorAca(sucursal, "dueno@test.com")).thenReturn(true);
        when(usuarioRepo.findActivosBySucursalId(10)).thenReturn(List.of(juan, pedro));
    }

    @Test
    void empleadoNuevoEmpiezaSinDiasLaborables() {
        when(repo.findConfiguracion(10, 2)).thenReturn(Optional.empty());
        when(repo.findPorSucursal(10)).thenReturn(List.of());
        when(repo.findPorSucursalYEmpleados(10, List.of(2, 3))).thenReturn(List.of());

        List<EmpleadoDiasLaborablesDTO> lista = service.listarPorSucursal(10, "dueno@test.com");

        assertEquals(2, lista.size());
        assertTrue(lista.stream().allMatch(d -> d.getDiasLaborables().isEmpty()));
        assertTrue(service.diasLaborables(10, 2).isEmpty());
        assertFalse(service.trabajaElDia(10, 2, DayOfWeek.MONDAY));
    }

    @Test
    void asignaUnoOVariosDiasValidosYLosDevuelveOrdenados() {
        when(repo.findPorSucursalYEmpleados(eq(10), anyCollection())).thenReturn(List.of());

        service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                2, List.of("WEDNESDAY", "MONDAY"))), "dueno@test.com");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<EmpleadoDiasLaborables>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(repo).saveAll(captor.capture());
        List<EmpleadoDiasLaborables> guardados = new java.util.ArrayList<>();
        captor.getValue().forEach(guardados::add);

        assertEquals(1, guardados.size());
        assertEquals(Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), guardados.getFirst().getDias());
        assertEquals(10, guardados.getFirst().getId().getSucursalId());
        assertEquals(2, guardados.getFirst().getId().getEmpleadoId());
    }

    @Test
    void rechazaDiasEnLosQueLaSucursalEstaCerrada() {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                        2, List.of("MONDAY", "SUNDAY"))), "dueno@test.com"));

        assertTrue(ex.getMessage().contains("SUNDAY"));
        verify(repo, never()).saveAll(any());
    }

    @Test
    void rechazaDiaInvalido() {
        assertThrows(BadRequestException.class,
                () -> service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                        2, List.of("FUNDAMENTAL"))), "dueno@test.com"));
        verify(repo, never()).saveAll(any());
    }

    @Test
    void rechazaEmpleadoDeOtraSucursal() {
        assertThrows(ConflictException.class,
                () -> service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                        999, List.of("MONDAY"))), "dueno@test.com"));
        verify(repo, never()).saveAll(any());
    }

    @Test
    void rechazaDiasQueElEmpleadoYaTrabajaEnOtraSucursal() {
        EmpleadoDiasLaborables enOtraSucursal = new EmpleadoDiasLaborables(
                new EmpleadoDiasLaborablesId(20, 2),
                new HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)));
        when(repo.findVigentesEnOtrasSucursales(eq(10), anyCollection()))
                .thenReturn(List.of(enOtraSucursal));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                        2, List.of("WEDNESDAY", "MONDAY", "FRIDAY"))), "dueno@test.com"));

        assertEquals("Este empleado ya trabaja en otra sucursal el dia: LU, MI", ex.getMessage());
        verify(repo, never()).saveAll(any());
    }

    @Test
    void rechazaEmpleadorAjeno() {
        when(sucursalService.esEmpleadorAca(sucursal, "otro@test.com")).thenReturn(false);

        assertThrows(ForbiddenException.class,
                () -> service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                        2, List.of("MONDAY"))), "otro@test.com"));
        assertThrows(ForbiddenException.class, () -> service.listarPorSucursal(10, "otro@test.com"));
        verify(repo, never()).saveAll(any());
    }

    @Test
    void guardaCambiosDeVariosEmpleadosYBorraLosQueQuedanSinDias() {
        EmpleadoDiasLaborables configuracionPedro = new EmpleadoDiasLaborables(
                new EmpleadoDiasLaborablesId(10, 3), new HashSet<>(Set.of(DayOfWeek.FRIDAY)));
        when(repo.findPorSucursalYEmpleados(eq(10), anyCollection()))
                .thenReturn(List.of(configuracionPedro));

        service.actualizar(10, cambios(
                new EmpleadoDiasLaborablesActualizarDTO(2, List.of("MONDAY")),
                new EmpleadoDiasLaborablesActualizarDTO(3, List.of())), "dueno@test.com");

        verify(repo).saveAll(argThat(registros -> {
            List<EmpleadoDiasLaborables> lista = new java.util.ArrayList<>();
            registros.forEach(lista::add);
            return lista.size() == 1 && lista.getFirst().getId().getEmpleadoId().equals(2);
        }));
        verify(repo).deleteAllInBatch(List.of(configuracionPedro));
    }

    @Test
    void diasDuplicadosNoSePersistenDosVeces() {
        when(repo.findPorSucursalYEmpleados(eq(10), anyCollection())).thenReturn(List.of());

        service.actualizar(10, cambios(new EmpleadoDiasLaborablesActualizarDTO(
                2, List.of("MONDAY", "LUNES", "MONDAY"))), "dueno@test.com");

        verify(repo).saveAll(argThat(registros -> {
            List<EmpleadoDiasLaborables> lista = new java.util.ArrayList<>();
            registros.forEach(lista::add);
            return lista.size() == 1 && lista.getFirst().getDias().size() == 1;
        }));
    }

    @Test
    void rechazaCambiosDuplicadosDelMismoEmpleado() {
        assertThrows(BadRequestException.class, () -> service.actualizar(10, cambios(
                new EmpleadoDiasLaborablesActualizarDTO(2, List.of("MONDAY")),
                new EmpleadoDiasLaborablesActualizarDTO(2, List.of("FRIDAY"))), "dueno@test.com"));
        verify(repo, never()).saveAll(any());
    }

    private SucursalDiasLaborablesActualizarDTO cambios(
            EmpleadoDiasLaborablesActualizarDTO... cambios) {
        return new SucursalDiasLaborablesActualizarDTO(List.of(cambios));
    }

    private Usuario usuario(Integer id, String email) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail(email);
        u.setNombre("Empleado " + id);
        u.setApellido("Prueba");
        return u;
    }
}
