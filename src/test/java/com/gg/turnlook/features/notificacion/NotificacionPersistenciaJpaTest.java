package com.gg.turnlook.features.notificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.features.chat.ChatService;
import com.gg.turnlook.features.chat.dto.ConversacionCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.notificacion.dto.NotificacionDTO;
import com.gg.turnlook.features.pago.MercadoPagoGateway;
import com.gg.turnlook.features.pago.MercadoPagoService;
import com.gg.turnlook.features.pago.PagoMercadoPago;
import com.gg.turnlook.features.resenia.dto.ReseniaCrearDTO;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.servicio.ServicioRepository;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import com.gg.turnlook.features.sucursal.SucursalService;
import com.gg.turnlook.features.solicitud.empleado.SolicitudEmpleadoService;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborables;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesId;
import com.gg.turnlook.features.sucursal.diaslaborables.EmpleadoDiasLaborablesRepository;
import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleadorService;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorCrearDTO;
import com.gg.turnlook.features.solicitud.empleador.dto.UbicacionSolicitudDTO;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;
import com.gg.turnlook.features.turno.TurnoBajaService;
import com.gg.turnlook.features.turno.TurnoScheduler;
import com.gg.turnlook.features.turno.TurnoService;
import com.gg.turnlook.features.turno.dto.TurnoCrearDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.UsuarioEmailDTO;
import com.gg.turnlook.features.usuario.rol.ERol;
import com.gg.turnlook.features.usuario.rol.Rol;
import com.gg.turnlook.features.usuario.rol.RolRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.open-in-view=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "jwt.secret=local-test-secret-only-32-characters-minimum",
        "resend.api-key=test",
        "resend.from=test@example.com",
        "whatsapp.gateway.url=http://localhost:9999",
        "whatsapp.gateway.api-key=test",
        "mercadopago.access-token=test",
        "cloudinary.cloud-name=test",
        "cloudinary.api-key=test",
        "cloudinary.api-secret=test",
        "app.realtime.redis.enabled=false"
})
class NotificacionPersistenciaJpaTest {

    @Autowired TurnoService turnoService;
    @Autowired NotificacionService notificacionService;
    @Autowired NotificacionEventosService eventos;
    @Autowired TurnoBajaService turnoBajaService;
    @Autowired TurnoScheduler scheduler;
    @Autowired MercadoPagoService mercadoPagoService;
    @Autowired SolicitudEmpleadorService solicitudService;
    @Autowired SolicitudEmpleadoService invitacionService;
    @Autowired SucursalService sucursalService;
    @Autowired UsuarioService usuarioService;
    @Autowired ChatService chatService;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired SucursalRepository sucursalRepository;
    @Autowired ServicioRepository servicioRepository;
    @Autowired TurnoRepository turnoRepository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired RolRepository roles;
    @Autowired EmpleadoDiasLaborablesRepository diasLaborables;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean(name = "taskScheduler") TaskScheduler taskScheduler;
    @MockitoBean MercadoPagoGateway mercadoPagoGateway;

    private Datos datos;

    @DynamicPropertySource
    static void baseAislada(DynamicPropertyRegistry propiedades) {
        if (Boolean.getBoolean("notificaciones.test.postgres")) {
            // Solo el servidor local y la base dedicada: Hibernate crea y elimina el esquema.
            propiedades.add("spring.datasource.url",
                    () -> "jdbc:postgresql://127.0.0.1:55432/appointmee_notificaciones_test");
            propiedades.add("spring.datasource.username", () -> "postgres");
        } else {
            propiedades.add("spring.datasource.url",
                    () -> "jdbc:h2:mem:notificacion-persistencia;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
            propiedades.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
            propiedades.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        }
    }

    @BeforeEach
    void prepararDatosConfirmados() {
        String filtroIndice = Boolean.getBoolean("notificaciones.test.postgres")
                ? " where clave_evento is not null" : "";
        jdbc.execute("create unique index if not exists uq_notificaciones_usuario_clave_evento"
                + " on notificaciones (usuario_id, clave_evento)" + filtroIndice);
        datos = new TransactionTemplate(transactionManager).execute(status -> sembrar());
    }

    @Test
    void reservaPendienteSinAvisosYConfirmaPagoLocalParaLosTresDestinatarios() {
        TurnoCrearDTO reserva = new TurnoCrearDTO();
        reserva.setServicioId(datos.servicio().getId());
        reserva.setEmpleadoId(datos.empleado().getId());
        reserva.setFechaHora(horarioFuturo());
        turnoService.registrarTurno(reserva, datos.cliente().getEmail());
        Integer id = jdbc.queryForObject("select id from turnos where cliente_id = ?",
                Integer.class, datos.cliente().getId());
        assertEquals(EstadoTurno.PENDIENTE, turnoService.verificarTurnoParaWebhook(id));
        destinatarios().forEach(usuario -> assertTrue(leer(usuario).isEmpty()));

        turnoService.confirmarPagoEnLocal(id, datos.cliente().getEmail());

        assertEquals(EstadoTurno.CONFIRMADO, turnoService.verificarTurnoParaWebhook(id));
        verificarTurno(id, "Turno confirmado", "fue confirmado.");
    }

    @Test
    void webhookConfirmaRechazaYOmiteUnEstadoSinCambios() throws Exception {
        Integer confirmado = guardarTurno(EstadoTurno.PENDIENTE, horarioFuturo());
        Integer rechazado = guardarTurno(EstadoTurno.PENDIENTE, horarioFuturo());
        when(mercadoPagoGateway.obtenerPago(1L)).thenReturn(new PagoMercadoPago("approved", confirmado.toString()));
        when(mercadoPagoGateway.obtenerPago(2L)).thenReturn(new PagoMercadoPago("rejected", rechazado.toString()));
        when(mercadoPagoGateway.obtenerPago(3L)).thenReturn(new PagoMercadoPago("in_process", confirmado.toString()));
        mercadoPagoService.procesarWebhook(1L);
        mercadoPagoService.procesarWebhook(1L);
        mercadoPagoService.procesarWebhook(2L);
        mercadoPagoService.procesarWebhook(3L);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Turno turno = turnoService.listarTurnoPorId(confirmado);
            turno.setFechaModificacionEstado(LocalDateTime.now());
            eventos.turnoCambioEstado(turno, EstadoTurno.CONFIRMADO);
            eventos.turnoCambioEstado(turno, EstadoTurno.PENDIENTE);
        });
        verificarTurno(confirmado, "Turno confirmado", "fue confirmado.");
        verificarTurno(rechazado, "Pago rechazado", "fue rechazado.");
        destinatarios().forEach(usuario -> assertEquals(2, leer(usuario).size()));
    }

    @Test
    void cancelaManualmenteYFinaliza() {
        Integer cancelado = guardarTurno(EstadoTurno.CONFIRMADO, horarioFuturo());
        Integer realizado = guardarTurno(EstadoTurno.CONFIRMADO, LocalDateTime.now().minusDays(1));
        turnoService.cancelarTurno(cancelado, datos.cliente().getEmail());
        turnoService.finalizarTurno(realizado, datos.empleador().getEmail());
        verificarTurno(cancelado, "Turno cancelado", "fue cancelado.");
        verificarTurno(realizado, "Turno realizado", "fue marcado como realizado.");
    }

    @Test
    void schedulerRechazaElTurnoPendienteVencido() {
        Integer id = guardarTurno(EstadoTurno.PENDIENTE, horarioFuturo());
        jdbc.update("update turnos set fecha_reserva = ? where id = ?",
                LocalDateTime.now().minusHours(2), id);
        scheduler.cancelarTurnosPendientesVencidos();
        assertEquals(EstadoTurno.PAGO_RECHAZADO, turnoService.verificarTurnoParaWebhook(id));
        verificarTurno(id, "Pago rechazado", "fue rechazado.");
    }

    @Test
    void cancelaPorCierreYPorBajaInclusoParaElEmpleadoDadoDeBaja() {
        Integer cierre = guardarTurno(EstadoTurno.CONFIRMADO, horarioFuturo());
        Integer baja = guardarTurno(EstadoTurno.PENDIENTE, horarioFuturo().plusDays(1));
        assertEquals(1, turnoBajaService.cancelarPorCierreExcepcional(
                datos.sucursal().getId(), horarioFuturo().toLocalDate()));
        usuarioService.borrarCuentaPropia(datos.empleado().getEmail());

        verificarTurno(cierre, "Turno cancelado", "fue cancelado.");
        verificarTurno(baja, "Turno cancelado", "fue cancelado.");
    }

    @Test
    void invitacionesNotificanEnvioRecepcionAceptacionYRechazo() {
        Usuario segundo = nuevoUsuario("Invitado", UUID.randomUUID().toString());
        for (Usuario invitado : List.of(datos.cliente(), segundo)) {
            UsuarioEmailDTO destinatario = new UsuarioEmailDTO();
            destinatario.setEmail(invitado.getEmail());
            sucursalService.agregarEmpleado(datos.sucursal().getId(), destinatario, datos.empleador().getEmail());
            Integer id = jdbc.queryForObject("select id from solicitudes_empleado where empleado_id = ?",
                    Integer.class, invitado.getId());
            verificar(datos.empleador(), id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD_EMPLEADO,
                    "Invitación enviada", invitado.getNombre());
            verificar(invitado, id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD_EMPLEADO,
                    "Nueva invitación de trabajo", datos.sucursal().getNombre());
            assertTrue(invitacionService.verDetallesSolicitud(id, invitado.getEmail()).isEsInvitado());
            assertFalse(invitacionService.verDetallesSolicitud(id, datos.empleador().getEmail()).isEsInvitado());
            assertThrows(ForbiddenException.class,
                    () -> invitacionService.verDetallesSolicitud(id, datos.empleado().getEmail()));
            if (invitado == datos.cliente()) {
                invitacionService.aceptarSolicitud(id, invitado.getEmail());
                verificar(datos.empleador(), id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD_EMPLEADO,
                        "Invitación aceptada", invitado.getNombre());
            } else {
                invitacionService.rechazarSolicitud(id, invitado.getEmail());
                verificar(datos.empleador(), id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD_EMPLEADO,
                        "Invitación rechazada", invitado.getNombre());
            }
            assertThrows(ConflictException.class, () -> invitacionService.rechazarSolicitud(id, invitado.getEmail()));
            assertEquals(1, leer(invitado).size());
        }
        assertEquals(4, leer(datos.empleador()).size());
        assertTrue(leer(datos.empleado()).isEmpty());
    }

    @Test
    void solicitudesNotificanAlPropietarioYALosAdministradoresActivos() {
        List<Usuario> administradores = new TransactionTemplate(transactionManager).execute(status -> {
            Rol administrador = rol(ERol.ADMINISTRADOR);
            String sufijo = UUID.randomUUID().toString();
            Usuario primero = nuevoUsuario("Admin", sufijo);
            Usuario segundo = nuevoUsuario("OtraAdmin", sufijo);
            Usuario inactivo = nuevoUsuario("Inactivo", sufijo);
            for (Usuario usuario : List.of(primero, segundo, inactivo)) usuario.getRoles().add(administrador);
            inactivo.setActivo(false);
            return List.of(primero, segundo, inactivo);
        });
        String email = datos.cliente().getEmail();
        Integer aprobada = enviarSolicitud(email);
        solicitudService.aprobarSolicitud(aprobada);
        Integer rechazada = enviarSolicitud(email);
        solicitudService.rechazarSolicitud(rechazada);
        assertThrows(ConflictException.class, () -> solicitudService.aprobarSolicitud(rechazada));
        verificarSolicitud(aprobada, "Solicitud aprobada", "fue aprobada.");
        verificarSolicitud(rechazada, "Solicitud rechazada", "fue rechazada.");
        for (Usuario administrador : administradores.subList(0, 2)) {
            for (Integer id : List.of(aprobada, rechazada)) {
                verificar(administrador, id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD,
                        "Nueva solicitud de sucursal", "pendiente de revisión.");
                assertEquals(email, solicitudService.verDetallesSolicitud(id, administrador.getEmail())
                        .getUsuario().getEmail());
            }
            assertEquals(2, leer(administrador).size());
        }
        assertTrue(leer(administradores.getLast()).isEmpty());
        assertEquals(4, leer(datos.cliente()).size());
        assertTrue(leer(datos.empleado()).isEmpty());
        assertTrue(leer(datos.empleador()).isEmpty());
    }

    @Test
    void reseniasDeDosTurnosCoexistenConLosOtrosTiposYSoloSeAvisanAlPersonal() {
        Integer primero = guardarTurno(EstadoTurno.REALIZADO, LocalDateTime.now().minusDays(1));
        Integer segundo = guardarTurno(EstadoTurno.CONFIRMADO, LocalDateTime.now().minusDays(2));
        turnoService.finalizarTurno(segundo, datos.empleador().getEmail());
        enviarSolicitud(datos.empleado().getEmail());
        ReseniaCrearDTO resenia = new ReseniaCrearDTO();
        resenia.setPuntuacion(5);
        resenia.setComentario("Muy buen servicio");
        for (Usuario ajeno : List.of(datos.empleado(), datos.empleador())) {
            assertThrows(ForbiddenException.class,
                    () -> turnoService.reseniarTurno(primero, resenia, ajeno.getEmail()));
        }
        for (Integer id : List.of(primero, segundo)) {
            boolean incluyeEmpleado = id.equals(primero);
            resenia.setIncluirEmpleado(incluyeEmpleado);
            turnoService.reseniarTurno(id, resenia, datos.cliente().getEmail());
            var publicada = turnoService.verDetalleTurnoPropio(datos.cliente().getEmail(), id).getResenia();
            assertNotNull(publicada);
            assertEquals(5, publicada.getPuntuacion());
            assertEquals("Muy buen servicio", publicada.getComentario());
            assertNotNull(publicada.getFechaResenia());
            assertEquals(incluyeEmpleado ? datos.empleado().getId() : null, jdbc.queryForObject(
                    "select empleado_id from resenias where turno_id = ?", Integer.class, id));
            assertThrows(ConflictException.class,
                    () -> turnoService.reseniarTurno(id, resenia, datos.cliente().getEmail()));
            verificar(datos.empleado(), id, TipoNotificacion.RESENAS, TipoDestinoNotificacion.TURNO,
                    "Nueva reseña recibida", "Corte");
            verificar(datos.empleador(), id, TipoNotificacion.RESENAS, TipoDestinoNotificacion.TURNO,
                    "Nueva reseña en tu sucursal", "Un turno en tu sucursal recibió una calificación.");
            assertEquals("Muy buen servicio", turnoService.verDetalleTurnoPorSucursal(id, datos.empleador().getEmail())
                    .getResenia().getComentario());
        }
        assertEquals(List.of(TipoNotificacion.TURNOS),
                leer(datos.cliente()).stream().map(NotificacionDTO::getTipo).toList());
        assertEquals(Set.of(TipoNotificacion.TURNOS, TipoNotificacion.SOLICITUDES, TipoNotificacion.RESENAS),
                Set.copyOf(leer(datos.empleado()).stream().map(NotificacionDTO::getTipo).toList()));
    }

    @Test
    void empleadorTitularPuedeReseniarDesdeElDetalleDeSuSucursal() {
        Turno turno = new Turno(LocalDateTime.now().minusDays(1), datos.empleador(),
                datos.empleado(), datos.servicio());
        turno.setEstado(EstadoTurno.REALIZADO);
        Integer id = turnoRepository.save(turno).getId();
        assertTrue(turnoService.verDetalleTurnoPorSucursal(id, datos.empleador().getEmail())
                .isEsClientePropietario());
        assertFalse(turnoService.verDetalleTurnoPorSucursal(id, datos.empleado().getEmail())
                .isEsClientePropietario());
        ReseniaCrearDTO resenia = new ReseniaCrearDTO();
        resenia.setPuntuacion(4);
        turnoService.reseniarTurno(id, resenia, datos.empleador().getEmail());
        assertEquals(4, turnoService.verDetalleTurnoPorSucursal(id, datos.empleador().getEmail())
                .getResenia().getPuntuacion());
        assertTrue(leer(datos.empleador()).isEmpty());
        verificar(datos.empleado(), id, TipoNotificacion.RESENAS, TipoDestinoNotificacion.TURNO,
                "Nueva reseña recibida", "Corte");
    }

    @Test
    void solicitudPuedeNotificarAUnUsuarioNuevoEnLaMismaTransaccion() {
        Usuario nuevo = new TransactionTemplate(transactionManager).execute(status -> {
            Usuario usuario = nuevoUsuario("Nuevo", UUID.randomUUID().toString());
            solicitudService.registrarSolicitud(solicitud(), usuario.getEmail());
            return usuario;
        });
        assertEquals(1, leer(nuevo).size());
        assertEquals("Solicitud enviada", leer(nuevo).getFirst().getTitulo());
    }

    @Test
    void rollbackDelCambioNoDejaNotificacionesNiConfirmaElTurno() {
        Integer id = guardarTurno(EstadoTurno.PENDIENTE, horarioFuturo());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            turnoService.setearPagoAprobado(id);
            status.setRollbackOnly();
        });
        assertEquals(EstadoTurno.PENDIENTE, turnoService.verificarTurnoParaWebhook(id));
        destinatarios().forEach(usuario -> assertTrue(leer(usuario).isEmpty()));
    }

    @Test
    void dosTransaccionesReprocesanElEventoSinDuplicarAvisosNiOutbox() throws Exception {
        Integer id = guardarTurno(EstadoTurno.CONFIRMADO, horarioFuturo());
        CountDownLatch listos = new CountDownLatch(2);
        Runnable reproducirEvento = () -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Turno turno = turnoService.listarTurnoPorId(id);
            listos.countDown();
            try {
                assertTrue(listos.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new AssertionError(ex);
            }
            eventos.turnoCambioEstado(turno, EstadoTurno.PENDIENTE);
        });
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(reproducirEvento);
            var segundo = ejecutor.submit(reproducirEvento);
            primero.get(15, TimeUnit.SECONDS);
            segundo.get(15, TimeUnit.SECONDS);
        }
        verificarTurno(id, "Turno confirmado", "fue confirmado.");
        for (Usuario usuario : destinatarios()) {
            assertEquals(1, jdbc.queryForObject(
                    "select count(*) from realtime_outbox where recipient = ? and destination = '/queue/notificaciones'",
                    Integer.class, usuario.getEmail()));
        }
    }

    @Test
    void chatMantieneSusNoLeidosSinNotificacionesInApp() {
        Integer turno = guardarTurno(EstadoTurno.CONFIRMADO, horarioFuturo());
        ConversacionCrearDTO conversacion = new ConversacionCrearDTO();
        conversacion.setTurnoId(turno);
        Integer id = chatService.crear(conversacion, datos.cliente().getEmail()).getId();
        MensajeCrearDTO mensaje = new MensajeCrearDTO();
        mensaje.setContenido("Consulta sobre el turno");
        mensaje.setClienteMensajeId(UUID.randomUUID());
        chatService.enviar(id, mensaje, datos.cliente().getEmail());
        assertEquals(1L, chatService.listar(datos.empleado().getEmail()).getFirst().getNoLeidos());
        chatService.marcarLeido(id, datos.empleado().getEmail());
        assertEquals(0L, chatService.listar(datos.empleado().getEmail()).getFirst().getNoLeidos());
        destinatarios().forEach(usuario -> assertTrue(leer(usuario).isEmpty()));
    }

    private Datos sembrar() {
        String sufijo = UUID.randomUUID().toString();
        Usuario empleador = nuevoUsuario("Empleador", sufijo);
        Usuario cliente = nuevoUsuario("Cliente", sufijo);
        Usuario empleado = nuevoUsuario("Empleado", sufijo);
        empleado.getRoles().add(rol(ERol.EMPLEADO));
        rol(ERol.EMPLEADOR);
        Sucursal sucursal = new Sucursal("Sucursal", "Calle " + sufijo, "12345678", "Descripcion",
                LocalTime.of(9, 0), LocalTime.of(18, 0), null, empleador);
        sucursal.setPermitePagoEnLocal(true);
        sucursal.getEmpleados().add(empleado);
        sucursalRepository.save(sucursal);
        Servicio servicio = new Servicio("Corte", "Descripcion", 30, new BigDecimal("1000"), sucursal);
        servicio.getEmpleadosHabilitados().add(empleado);
        servicioRepository.save(servicio);
        diasLaborables.save(new EmpleadoDiasLaborables(
                new EmpleadoDiasLaborablesId(sucursal.getId(), empleado.getId()), EnumSet.allOf(DayOfWeek.class)));
        return new Datos(cliente, empleado, empleador, sucursal, servicio);
    }

    private Usuario nuevoUsuario(String nombre, String sufijo) {
        return usuarioRepository.save(new Usuario(nombre, "Prueba",
                nombre.toLowerCase(java.util.Locale.ROOT) + "-" + sufijo + "@example.com", "hash"));
    }

    private Rol rol(ERol tipo) {
        return roles.findByRol(tipo).orElseGet(() -> {
            Rol rol = new Rol();
            rol.setRol(tipo);
            return roles.save(rol);
        });
    }

    private LocalDateTime horarioFuturo() {
        return LocalDate.now().plusDays(2).atTime(10, 0);
    }

    private Integer guardarTurno(EstadoTurno estado, LocalDateTime fecha) {
        Turno turno = new Turno(fecha, datos.cliente(), datos.empleado(), datos.servicio());
        turno.setEstado(estado);
        return turnoRepository.save(turno).getId();
    }

    private SolicitudEmpleadorCrearDTO solicitud() {
        UbicacionSolicitudDTO ubicacion = new UbicacionSolicitudDTO();
        ubicacion.setDireccion("Calle 1");
        ubicacion.setLatitud(-34.6);
        ubicacion.setLongitud(-58.4);
        ubicacion.setGooglePlaceId("place-test");
        SolicitudEmpleadorCrearDTO solicitud = new SolicitudEmpleadorCrearDTO();
        solicitud.setMotivo("Quiero registrar una nueva sucursal.");
        solicitud.setUbicaciones(List.of(ubicacion));
        return solicitud;
    }

    private Integer enviarSolicitud(String email) {
        solicitudService.registrarSolicitud(solicitud(), email);
        Integer id = jdbc.queryForObject("""
                select s.id from solicitudes_empleador s join usuarios u on u.id = s.usuario_id
                where u.email = ? and s.estado = 'PENDIENTE'
                """, Integer.class, email);
        Usuario propietario = usuarioRepository.findByEmailAndActivoTrue(email).orElseThrow();
        verificar(propietario, id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD,
                "Solicitud enviada", "fue enviada correctamente.");
        return id;
    }

    private List<Usuario> destinatarios() {
        return List.of(datos.cliente(), datos.empleado(), datos.empleador());
    }

    private void verificarTurno(Integer id, String titulo, String mensaje) {
        destinatarios().forEach(usuario -> verificar(usuario, id, TipoNotificacion.TURNOS,
                TipoDestinoNotificacion.TURNO, titulo, mensaje));
    }

    private void verificarSolicitud(Integer id, String titulo, String mensaje) {
        verificar(datos.cliente(), id, TipoNotificacion.SOLICITUDES, TipoDestinoNotificacion.SOLICITUD,
                titulo, mensaje);
    }

    private void verificar(Usuario usuario, Integer id, TipoNotificacion tipo,
                           TipoDestinoNotificacion destino, String titulo, String mensaje) {
        List<NotificacionDTO> encontradas = leer(usuario).stream().filter(n ->
                n.getTipo() == tipo && n.getDestinoId().equals(id) && n.getTitulo().equals(titulo)).toList();
        assertEquals(1, encontradas.size(), titulo + " para " + usuario.getNombre());
        NotificacionDTO aviso = encontradas.getFirst();
        assertEquals(destino, aviso.getDestinoTipo());
        assertEquals(destino == TipoDestinoNotificacion.SOLICITUD ? null : datos.sucursal().getId(),
                aviso.getSucursalId());
        assertTrue(aviso.getMensaje().contains(mensaje), aviso.getMensaje());
        assertNotNull(aviso.getFecha());
        assertFalse(aviso.isLeida());
        assertNotNull(jdbc.queryForObject("select clave_evento from notificaciones where id = ?",
                String.class, aviso.getId()));
    }

    private List<NotificacionDTO> leer(Usuario usuario) {
        return notificacionService.listar(usuario.getEmail(), null, null, 0, 50).getContenido();
    }

    private record Datos(Usuario cliente, Usuario empleado, Usuario empleador,
                         Sucursal sucursal, Servicio servicio) {
    }
}
