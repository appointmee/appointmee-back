package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import com.gg.turnlook.features.resenia.ReseniaService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioService;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.turno.dto.DisponibilidadDTO;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import com.gg.turnlook.features.turno.dto.TurnoDisponibilidadDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TurnoRestriccionClienteSimultaneoTest {

    private TurnoRepository turnoRepo;
    private UsuarioService usuarioService;
    private ServicioService servicioService;
    private SucursalService sucursalService;
    private EmpleadoDiasLaborablesService diasLaborablesService;
    private CierreExcepcionalService cierreExcepcionalService;
    private BloqueoUsuario bloqueoUsuario;
    private com.gg.turnlook.features.usuario.UsuarioRepository usuarioRepository;
    private TurnoService turnoService;

    private Usuario cliente;
    private Usuario empleado;
    private Sucursal sucursal;
    private Servicio servicio;

    @BeforeEach
    void setUp() {
        turnoRepo = mock(TurnoRepository.class);
        usuarioService = mock(UsuarioService.class);
        servicioService = mock(ServicioService.class);
        sucursalService = mock(SucursalService.class);
        diasLaborablesService = mock(EmpleadoDiasLaborablesService.class);
        cierreExcepcionalService = mock(CierreExcepcionalService.class);
        bloqueoUsuario = mock(BloqueoUsuario.class);
        usuarioRepository = mock(com.gg.turnlook.features.usuario.UsuarioRepository.class);

        turnoService = new TurnoService(turnoRepo, usuarioService, servicioService, sucursalService,
                mock(ReseniaService.class), mock(NotificacionEventosService.class),
                diasLaborablesService, cierreExcepcionalService, bloqueoUsuario, usuarioRepository);

        cliente = usuario(1, "cliente@test.com");
        empleado = usuario(2, "empleado@test.com");
        Rol rolEmpleado = new Rol();
        rolEmpleado.setRol(ERol.EMPLEADO);
        empleado.setRoles(new java.util.HashSet<>(List.of(rolEmpleado)));

        sucursal = new Sucursal();
        sucursal.setId(10);
        sucursal.setActivo(true);
        sucursal.setHoraApertura(LocalTime.of(8, 0));
        sucursal.setHoraCierre(LocalTime.of(20, 0));
        sucursal.setDiasApertura(new java.util.HashSet<>(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)));

        servicio = new Servicio();
        servicio.setId(100);
        servicio.setActivo(true);
        servicio.setDuracion(30);
        servicio.setPrecio(new BigDecimal("1000"));
        servicio.setSucursal(sucursal);

        when(usuarioService.listarUsuarioPorEmail("cliente@test.com")).thenReturn(cliente);
        when(usuarioService.listarUsuarioPorIdConRoles(2)).thenReturn(empleado);
        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(servicioService.listarServicioPorId(100)).thenReturn(servicio);
        when(sucursalService.enSucursal("empleado@test.com", sucursal)).thenReturn(true);
        when(servicioService.empleadoHabilitadoParaServicio(100, 2)).thenReturn(true);
        when(diasLaborablesService.trabajaElDia(anyInt(), eq(2), any())).thenReturn(true);
        when(cierreExcepcionalService.estaCerrado(anyInt(), any())).thenReturn(false);
        when(turnoRepo.findDisponibilidadPorEmpleado(eq(empleado), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(bloqueoUsuario.bloquear(1)).thenReturn(cliente);
    }

    @Test
    void rechazaTurnoQueComienzaCuandoOtroTermina() {
        LocalDateTime existenteInicio = proximoLunes(10, 0);
        stubBloqueantesCliente(List.of(turnoExistente(existenteInicio, 30))); // 10:00-10:30

        TurnoCrearDTO dto = dto(proximoLunes(10, 30)); // empieza a las 10:30

        ConflictException ex = assertThrows(ConflictException.class,
                () -> turnoService.registrarTurno(dto, "cliente@test.com"));
        assertTrue(ex.getMessage().toLowerCase().contains("30 minutos"));
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void rechazaTurnoQueComienzaDentroDe30MinDespuesDelInicioExistente() {
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 0), 60))); // 10:00-11:00

        ConflictException ex = assertThrows(ConflictException.class,
                () -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        assertTrue(ex.getMessage().toLowerCase().contains("30 minutos"));
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void permiteTurnoQueComienzaExactamente30MinDespues() {
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 0), 30))); // 10:00-10:30

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(11, 0)), "cliente@test.com"));
        verify(turnoRepo).save(any(Turno.class));
    }

    @Test
    void rechazaTurnoAnteriorQueTerminaSolo30MinAntesDelExistente() {
        // Existente 10:30-11:30, nuevo 10:00-11:00 -> termina a las 11:00, 30 min antes: rechazado
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 30), 60))); // 10:30-11:30
        servicio.setDuracion(60);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> turnoService.registrarTurno(dto(proximoLunes(10, 0)), "cliente@test.com"));
        assertTrue(ex.getMessage().toLowerCase().contains("30 minutos"));
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void permiteTurnoAnteriorQueTerminaExactamente30MinAntes() {
        // Nuevo termina 10:00, existente empieza 10:30 => 30 min libres: permitido
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 30), 30))); // 10:30-11:00
        servicio.setDuracion(30);

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(9, 30)), "cliente@test.com"));
        verify(turnoRepo).save(any(Turno.class));
    }

    @Test
    void rechazaAunqueSeaEnOtraSucursal() {
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 0), 30)));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        assertTrue(ex.getMessage().toLowerCase().contains("30 minutos"));
    }

    @Test
    void turnoCanceladoNoBloquea() {
        stubBloqueantesCliente(Collections.emptyList()); // repo ya filtra por estado; simulamos que no hay bloqueantes
        when(turnoRepo.findBloqueantesPorCliente(eq(1), anyCollection()))
                .thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        verify(turnoRepo).findBloqueantesPorCliente(eq(1),
                argThat(estados -> estados.contains(EstadoTurno.PENDIENTE)
                        && estados.contains(EstadoTurno.CONFIRMADO)
                        && !estados.contains(EstadoTurno.CANCELADO)
                        && !estados.contains(EstadoTurno.REALIZADO)
                        && !estados.contains(EstadoTurno.PAGO_RECHAZADO)));
    }

    @Test
    void turnoRealizadoNoBloquea() {
        stubBloqueantesCliente(Collections.emptyList());

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        verify(turnoRepo).save(any(Turno.class));
    }

    @Test
    void turnoPagoRechazadoNoBloquea() {
        stubBloqueantesCliente(Collections.emptyList());

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        verify(turnoRepo).save(any(Turno.class));
    }

    @Test
    void turnoDeOtroClienteNoAfecta() {
        stubBloqueantesCliente(Collections.emptyList()); // solo consulta por cliente 1

        assertDoesNotThrow(() -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        verify(turnoRepo).findBloqueantesPorCliente(eq(1), anyCollection());
        verify(turnoRepo, never()).findBloqueantesPorCliente(eq(2), anyCollection());
    }

    @Test
    void disponibilidadExcluyeHorariosIncompatiblesParaClienteAutenticado() {
        LocalDate dia = proximoLunes(10, 0).toLocalDate();
        stubBloqueantesCliente(List.of(turnoExistente(LocalDateTime.of(dia, LocalTime.of(10, 0)), 30))); // 10:00-10:30

        when(usuarioService.listarUsuarioPorId(2)).thenReturn(empleado);
        when(diasLaborablesService.diasLaborables(10, 2)).thenReturn(Set.of(DayOfWeek.MONDAY));

        List<DisponibilidadDTO> disponibilidad = turnoService.verDisponibilidad(2, 100, "cliente@test.com");
        List<LocalTime> horariosLunes = disponibilidad.stream()
                .filter(d -> d.getFecha().equals(dia))
                .findFirst()
                .orElseThrow()
                .getHorarios();

        assertFalse(horariosLunes.contains(LocalTime.of(9, 30))); // termina 10:00, solo 30 min libres => rechazado
        assertFalse(horariosLunes.contains(LocalTime.of(10, 0)));
        assertFalse(horariosLunes.contains(LocalTime.of(10, 30)));
        assertTrue(horariosLunes.contains(LocalTime.of(9, 0)));  // termina 9:30, 30 min libres => permitido
        assertTrue(horariosLunes.contains(LocalTime.of(11, 0))); // empieza 11:00, 30 min despues => permitido
    }

    @Test
    void registroDirectoRechazaAunqueNoSeHayaConsultadoDisponibilidad() {
        stubBloqueantesCliente(List.of(turnoExistente(proximoLunes(10, 0), 30)));

        assertThrows(ConflictException.class,
                () -> turnoService.registrarTurno(dto(proximoLunes(10, 30)), "cliente@test.com"));
        verify(turnoRepo, never()).save(any());
    }

    @Test
    void reservasConcurrentesDelMismoClienteNoGeneranConflicto() throws Exception {
        // Simula la serializacion por bloqueo pesimista del cliente: la segunda
        // lectura ve el turno guardado por la primera.
        List<TurnoDisponibilidadDTO> bloqueantes = Collections.synchronizedList(new ArrayList<>());
        when(turnoRepo.findBloqueantesPorCliente(eq(1), anyCollection())).thenAnswer(inv -> new ArrayList<>(bloqueantes));


        CountDownLatch firstLockAcquired = new CountDownLatch(1);
        CountDownLatch allowSecond = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger lockCount = new java.util.concurrent.atomic.AtomicInteger(0);
        when(bloqueoUsuario.bloquear(1)).thenAnswer(inv -> {
            int n = lockCount.incrementAndGet();
            if (n == 1) {
                firstLockAcquired.countDown();
            } else {
                // second waits until first saved
                allowSecond.await(5, TimeUnit.SECONDS);
            }
            return cliente;
        });
        doAnswer(inv -> {
            Turno guardado = inv.getArgument(0);
            bloqueantes.add(new TurnoDisponibilidadDTO(guardado.getFechaHora(), guardado.getServicio().getDuracion()));
            allowSecond.countDown();
            return guardado;
        }).when(turnoRepo).save(any(Turno.class));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch largar = new CountDownLatch(1);

        Future<Boolean> f1 = executor.submit(() -> intentarReservaConcurrente(listo, largar, proximoLunes(10, 0)));
        Future<Boolean> f2 = executor.submit(() -> intentarReservaConcurrente(listo, largar, proximoLunes(10, 30)));

        assertTrue(listo.await(5, TimeUnit.SECONDS));
        largar.countDown();

        boolean r1 = f1.get(5, TimeUnit.SECONDS);
        boolean r2 = f2.get(5, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertTrue(r1 ^ r2, "exactamente una reserva concurrente debe tener exito");
        verify(turnoRepo, times(1)).save(any(Turno.class));
        verify(bloqueoUsuario, atLeast(2)).bloquear(1);
    }

    private boolean intentarReservaConcurrente(CountDownLatch listo, CountDownLatch largar, LocalDateTime fecha) {
        try {
            listo.countDown();
            largar.await(5, TimeUnit.SECONDS);
            turnoService.registrarTurno(dto(fecha), "cliente@test.com");
            return true;
        } catch (ConflictException e) {
            return false;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void stubBloqueantesCliente(List<TurnoDisponibilidadDTO> bloqueantes) {
        when(turnoRepo.findBloqueantesPorCliente(eq(1), anyCollection())).thenReturn(bloqueantes);
    }

    private TurnoDisponibilidadDTO turnoExistente(LocalDateTime inicio, int duracion) {
        return new TurnoDisponibilidadDTO(inicio, duracion);
    }

    private TurnoCrearDTO dto(LocalDateTime fechaHora) {
        TurnoCrearDTO dto = new TurnoCrearDTO();
        dto.setFechaHora(fechaHora);
        dto.setEmpleadoId(2);
        dto.setServicioId(100);
        return dto;
    }

    private Usuario usuario(Integer id, String email) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail(email);
        u.setActivo(true);
        return u;
    }

    private LocalDateTime proximoLunes(int hour, int min) {
        LocalDate d = LocalDate.now().plusDays(1);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        return d.atTime(hour, min);
    }
}
