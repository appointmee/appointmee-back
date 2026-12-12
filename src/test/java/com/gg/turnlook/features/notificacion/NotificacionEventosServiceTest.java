package com.gg.turnlook.features.notificacion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleador;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificacionEventosServiceTest {

    private final NotificacionService notificacionService = mock(NotificacionService.class);
    private NotificacionEventosService service;

    @BeforeEach
    void setUp() {
        service = new NotificacionEventosService(notificacionService);
    }

    @Test
    void cambioEstadoTurnoAvisaAClienteProfesionalYEmpleadorSinDuplicar() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        Usuario empleador = usuario(3, "empleador@example.com");

        Turno t = turno(cliente, empleado, empleador); t.setEstado(EstadoTurno.CONFIRMADO);
        service.turnoCambioEstado(t, EstadoTurno.PENDIENTE);

        List<Registro> registros = registros();
        assertEquals(3, registros.size());
        assertEquals(List.of("cliente@example.com", "empleado@example.com", "empleador@example.com"),
                registros.stream().map(Registro::email).toList());
        assertTrue(registros.stream().allMatch(r -> r.tipo() == TipoNotificacion.TURNOS));
        assertTrue(registros.stream().allMatch(r -> r.destinoTipo() == TipoDestinoNotificacion.TURNO));
        assertTrue(registros.stream().allMatch(r -> Integer.valueOf(41).equals(r.destinoId())));
        assertTrue(registros.stream().allMatch(r -> r.claveEvento() != null && r.claveEvento().contains("TURNO:41:ESTADO:CONFIRMADO")));
    }

    @Test
    void cambioEstadoNoDuplicaCuandoEmpleadorEsElProfesional() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario profesional = usuario(2, "empleador@example.com");

        Turno t = turno(cliente, profesional, profesional); t.setEstado(EstadoTurno.CANCELADO);
        service.turnoCambioEstado(t, EstadoTurno.PENDIENTE);

        assertEquals(List.of("cliente@example.com", "empleador@example.com"),
                registros().stream().map(Registro::email).toList());
    }

    @Test
    void cambioEstadoPendienteNoGeneraNotificacion() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        Turno t = turno(cliente, empleado, null); t.setEstado(EstadoTurno.PENDIENTE);
        service.turnoCambioEstado(t, null);
        assertTrue(registros().isEmpty());
    }

    @Test
    void reseniaPublicadaNotificaEmpleadoYEmpleadorNoCliente() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        Usuario empleador = usuario(3, "empleador@example.com");

        service.reseniaPublicada(turno(cliente, empleado, empleador));

        List<Registro> registros = registros();
        assertEquals(2, registros.size());
        assertEquals(List.of("empleado@example.com", "empleador@example.com"),
                registros.stream().map(Registro::email).toList());
        assertTrue(registros.stream().allMatch(r -> r.tipo() == TipoNotificacion.RESENAS));
        assertTrue(registros.stream().allMatch(r -> r.destinoTipo() == TipoDestinoNotificacion.TURNO));
        assertTrue(registros.stream().noneMatch(r -> r.email().equals("cliente@example.com")));
    }

    @Test
    void solicitudEnviadaAprobadaYRechazadaNotificanSolicitante() {
        Usuario solicitante = usuario(5, "solicitante@example.com");
        SolicitudEmpleador solicitud = new SolicitudEmpleador("Quiero ser empleador", solicitante);
        solicitud.setId(12);

        service.solicitudEnviada(solicitud);
        Registro enviada = registros().getLast();
        assertEquals("solicitante@example.com", enviada.email());
        assertEquals(TipoNotificacion.SOLICITUDES, enviada.tipo());
        assertEquals(TipoDestinoNotificacion.SOLICITUD, enviada.destinoTipo());
        assertEquals(Integer.valueOf(12), enviada.destinoId());

        service.solicitudResuelta(solicitud, true);
        Registro aprobada = registros().getLast();
        assertEquals("Solicitud aprobada", aprobada.titulo());
        assertEquals(TipoNotificacion.SOLICITUDES, aprobada.tipo());

        service.solicitudResuelta(solicitud, false);
        Registro rechazada = registros().getLast();
        assertEquals("Solicitud rechazada", rechazada.titulo());
    }

    @Test
    void textosNoExponenEmailsNiDatosSensibles() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        Turno turno = turno(cliente, empleado, null);

        turno.setEstado(EstadoTurno.CONFIRMADO);
        service.turnoCambioEstado(turno, EstadoTurno.PENDIENTE);
        turno.setEstado(EstadoTurno.CANCELADO);
        service.turnoCambioEstado(turno, EstadoTurno.CONFIRMADO);
        turno.setEstado(EstadoTurno.REALIZADO);
        service.turnoCambioEstado(turno, EstadoTurno.CONFIRMADO);
        turno.setEstado(EstadoTurno.PAGO_RECHAZADO);
        service.turnoCambioEstado(turno, EstadoTurno.PENDIENTE);
        service.reseniaPublicada(turno);
        service.solicitudEnviada(new SolicitudEmpleador("Motivo", cliente));

        assertTrue(registros().stream().allMatch(r ->
                !r.titulo().contains("@") && !r.mensaje().contains("@")
                        && !r.titulo().contains("Ana") && !r.mensaje().contains("contrase")
                        && !r.mensaje().contains("token")));
    }

    @Test
    void falloAlNotificarNoInterrumpeADemasDestinatarios() {
        Usuario cliente = usuario(1, "cliente@example.com");
        Usuario empleado = usuario(2, "empleado@example.com");
        doThrow(new RuntimeException("fallo")).when(notificacionService)
                .registrarSiNoExiste(eq("cliente@example.com"), any(), anyString(), anyString(), any(), any(), any(), anyString());

        assertDoesNotThrow(() -> { Turno x = turno(cliente, empleado, null); x.setEstado(EstadoTurno.CONFIRMADO); service.turnoCambioEstado(x, EstadoTurno.PENDIENTE); });

        assertEquals(List.of("cliente@example.com", "empleado@example.com"),
                registros().stream().map(Registro::email).toList());
    }

    @Test
    void fallosDeDatosNoSePropagan() {
        assertDoesNotThrow(() -> service.turnoCambioEstado(null, EstadoTurno.PENDIENTE));
        assertDoesNotThrow(() -> service.reseniaPublicada(null));
        assertDoesNotThrow(() -> service.solicitudEnviada(null));
        assertDoesNotThrow(() -> service.solicitudResuelta(null, true));
    }

    private List<Registro> registros() {
        ArgumentCaptor<String> emails = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<TipoNotificacion> tipos = ArgumentCaptor.forClass(TipoNotificacion.class);
        ArgumentCaptor<String> titulos = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> mensajes = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<TipoDestinoNotificacion> destinos = ArgumentCaptor.forClass(TipoDestinoNotificacion.class);
        ArgumentCaptor<Integer> destinoIds = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<Integer> sucursalIds = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<String> claves = ArgumentCaptor.forClass(String.class);

        verify(notificacionService, atLeast(0)).registrarSiNoExiste(
                emails.capture(), tipos.capture(), titulos.capture(), mensajes.capture(),
                destinos.capture(), destinoIds.capture(), sucursalIds.capture(), claves.capture());

        List<Registro> resultado = new ArrayList<>();
        for (int i = 0; i < emails.getAllValues().size(); i++) {
            resultado.add(new Registro(
                    emails.getAllValues().get(i),
                    tipos.getAllValues().get(i),
                    titulos.getAllValues().get(i),
                    mensajes.getAllValues().get(i),
                    destinos.getAllValues().get(i),
                    destinoIds.getAllValues().get(i),
                    sucursalIds.getAllValues().get(i),
                    claves.getAllValues().get(i)));
        }
        return resultado;
    }

    private Usuario usuario(Integer id, String email) {
        Usuario usuario = new Usuario("Ana", "Apellido", email, "hash");
        usuario.setId(id);
        return usuario;
    }

    private Turno turno(Usuario cliente, Usuario empleado, Usuario empleador) {
        Sucursal sucursal = new Sucursal();
        sucursal.setId(7);
        sucursal.setEmpleador(empleador);
        Servicio servicioObj = new Servicio();
        servicioObj.setNombre("Corte");
        servicioObj.setSucursal(sucursal);
        Turno turno = new Turno();
        turno.setId(41);
        turno.setCliente(cliente);
        turno.setEmpleado(empleado);
        turno.setServicio(servicioObj);
        turno.setFechaHora(LocalDateTime.of(2026, 6, 10, 10, 0));
        return turno;
    }

    private record Registro(String email, TipoNotificacion tipo, String titulo, String mensaje,
                            TipoDestinoNotificacion destinoTipo, Integer destinoId,
                            Integer sucursalId, String claveEvento) {
    }
}
