package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.*;

import com.gg.turnlook.auth.jwt.JwtService;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioRepository;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.cierresexcepcionales.CierreExcepcionalService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesService;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolRepository;
import com.gg.turnlook.features.verificacion.canalEnvio.EmailService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:disp-auth;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "jwt.secret=local-test-secret-only-32-characters-minimum",
        "resend.api-key=test", "resend.from=test@example.com",
        "whatsapp.gateway.url=http://localhost:9999", "whatsapp.gateway.api-key=test",
        "mercadopago.access-token=test", "cloudinary.cloud-name=test",
        "cloudinary.api-key=test", "cloudinary.api-secret=test"
})
class DisponibilidadAutenticadaIntegrationTest {

    @LocalServerPort int port;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired SucursalRepository sucursales;
    @Autowired ServicioRepository servicios;
    @Autowired TurnoRepository turnos;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;

    @MockitoBean EmailService email;
    @MockitoBean EmpleadoDiasLaborablesService diasLaborablesService;
    @MockitoBean CierreExcepcionalService cierreExcepcionalService;

    private Usuario cliente;
    private Usuario empleado;
    private Servicio servicio;
    private LocalDate dia;

    @BeforeEach
    void setUp() {
        turnos.deleteAll();
        servicios.deleteAll();
        sucursales.deleteAll();
        usuarios.deleteAll();

        Rol rolCliente = roles.findByRol(ERol.CLIENTE).orElseGet(() -> {
            Rol r = new Rol(); r.setRol(ERol.CLIENTE); return roles.save(r);
        });
        Rol rolEmpleado = roles.findByRol(ERol.EMPLEADO).orElseGet(() -> {
            Rol r = new Rol(); r.setRol(ERol.EMPLEADO); return roles.save(r);
        });

        cliente = new Usuario("Cli", "Ent", "cliente@test.com", encoder.encode("Password123!"));
        cliente.setEmailVerificado(true);
        cliente.setActivo(true);
        cliente.setRoles(new java.util.HashSet<>(Set.of(rolCliente)));
        cliente = usuarios.saveAndFlush(cliente);

        empleado = new Usuario("Emp", "Leado", "empleado@test.com", encoder.encode("Password123!"));
        empleado.setEmailVerificado(true);
        empleado.setActivo(true);
        empleado.setRoles(new java.util.HashSet<>(Set.of(rolEmpleado)));
        empleado = usuarios.saveAndFlush(empleado);

        dia = LocalDate.now().plusDays(2);
        while (dia.getDayOfWeek() == DayOfWeek.SUNDAY) dia = dia.plusDays(1);

        Usuario empleador = new Usuario("Due", "No", "dueno@test.com", encoder.encode("Password123!"));
        empleador.setEmailVerificado(true);
        empleador.setActivo(true);
        empleador.setRoles(new java.util.HashSet<>(Set.of(rolEmpleado)));
        empleador = usuarios.saveAndFlush(empleador);

        Sucursal sucursal = new Sucursal();
        sucursal.setNombre("Sucursal Test");
        sucursal.setDireccion("Calle 123");
        sucursal.setDescripcion("desc");
        sucursal.setHoraApertura(LocalTime.of(8, 0));
        sucursal.setHoraCierre(LocalTime.of(12, 0));
        sucursal.setDiasApertura(new java.util.HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)));
        sucursal.setActivo(true);
        sucursal.setEmpleador(empleador);
        sucursal.setEmpleados(new java.util.HashSet<>(Set.of(empleado)));
        sucursal = sucursales.saveAndFlush(sucursal);

        servicio = new Servicio();
        servicio.setNombre("Corte");
        servicio.setDescripcion("desc");
        servicio.setDuracion(30);
        servicio.setPrecio(new java.math.BigDecimal("1000"));
        servicio.setActivo(true);
        servicio.setSucursal(sucursal);
        servicio.setEmpleadosHabilitados(new java.util.HashSet<>(Set.of(empleado)));
        servicio = servicios.saveAndFlush(servicio);

        when(diasLaborablesService.diasLaborables(anyInt(), anyInt()))
                .thenReturn(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY));
        when(cierreExcepcionalService.fechasCerradas(anyInt(), any(), any())).thenReturn(Set.of());
    }

    @Test
    void disponibilidadAutenticadaExcluyeHorariosIncompatiblesPorTurnoPendiente() throws Exception {
        crearTurnoExistente(LocalDateTime.of(dia, LocalTime.of(10, 0)), EstadoTurno.PENDIENTE);

        HttpResponse<String> response = getDisponibilidadConToken(jwt.generarToken(cliente));

        assertEquals(200, response.statusCode(), response.body());
        List<String> horarios = extraerHorarios(response.body(), dia.toString());
        assertFalse(horarios.contains("09:30:00"), "09:30 termina 10:00, solo 30 min libres");
        assertFalse(horarios.contains("10:00:00"));
        assertFalse(horarios.contains("10:30:00"));
        assertTrue(horarios.contains("09:00:00"), "09:00 termina 09:30, 30 min libres");
        assertTrue(horarios.contains("11:00:00"), "11:00 empieza 30 min despues del fin 10:30");
    }

    @Test
    void disponibilidadAutenticadaExcluyeHorariosIncompatiblesPorTurnoConfirmado() throws Exception {
        crearTurnoExistente(LocalDateTime.of(dia, LocalTime.of(10, 0)), EstadoTurno.CONFIRMADO);

        HttpResponse<String> response = getDisponibilidadConToken(jwt.generarToken(cliente));

        assertEquals(200, response.statusCode(), response.body());
        List<String> horarios = extraerHorarios(response.body(), dia.toString());
        assertFalse(horarios.contains("10:30:00"));
        assertTrue(horarios.contains("11:00:00"));
    }

    @Test
    void disponibilidadAnonimaMantieneComportamientoAnterior() throws Exception {
        crearTurnoExistente(LocalDateTime.of(dia, LocalTime.of(10, 0)), EstadoTurno.CONFIRMADO);

        HttpRequest request = HttpRequest.newBuilder(uriDisponibilidad()).GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode(), response.body());
        List<String> horarios = extraerHorarios(response.body(), dia.toString());
        assertTrue(horarios.contains("10:30:00"), "anonimo no debe filtrar por turnos de cliente");
    }

    private void crearTurnoExistente(LocalDateTime fechaHora, EstadoTurno estado) {
        Turno t = new Turno();
        t.setCliente(cliente);
        t.setEmpleado(empleado);
        t.setServicio(servicio);
        t.setFechaHora(fechaHora);
        t.setEstado(estado);
        t.setFechaReserva(LocalDateTime.now().minusDays(1));
        turnos.saveAndFlush(t);
    }

    private HttpResponse<String> getDisponibilidadConToken(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uriDisponibilidad())
                .header("Authorization", "Bearer " + token)
                .GET().build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uriDisponibilidad() {
        return URI.create("http://localhost:" + port
                + "/turnos/disponibilidad/empleado/" + empleado.getId()
                + "/servicio/" + servicio.getId());
    }

    private List<String> extraerHorarios(String body, String fecha) {
        // body is JSON array of {fecha:"yyyy-MM-dd", horarios:["HH:mm:ss",...]}
        // simple parsing to avoid adding dependencies
        int idxFecha = body.indexOf("\"fecha\":\"" + fecha + "\"");
        if (idxFecha < 0) return List.of();
        int idxHorarios = body.indexOf("\"horarios\"", idxFecha);
        int idxStart = body.indexOf('[', idxHorarios);
        int idxEnd = body.indexOf(']', idxStart);
        String arr = body.substring(idxStart + 1, idxEnd);
        if (arr.isBlank()) return List.of();
        return java.util.Arrays.stream(arr.split(","))
                .map(s -> s.replace("\"", "").trim())
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
