package com.gg.turnlook.features.notificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gg.turnlook.config.JacksonConfig;
import com.gg.turnlook.features.notificacion.dto.NotificacionDTO;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({NotificacionService.class, JacksonConfig.class})
class NotificacionRepositoryTest {

    @Autowired private NotificacionRepository repository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private NotificacionService service;

    private static final Pageable ORDEN = PageRequest.of(0, 10);

    @Test
    void persisteTipoTituloMensajeFechaYEstado() {
        Usuario ana = guardarUsuario("ana@example.com");

        Notificacion notificacion = new Notificacion();
        notificacion.setUsuario(ana);
        notificacion.setTipo(TipoNotificacion.TURNOS);
        notificacion.setTitulo("Turno confirmado");
        notificacion.setMensaje("Tu turno quedó confirmado para el viernes.");
        notificacion.setLeida(false);
        Integer id = repository.saveAndFlush(notificacion).getId();

        entityManager.clear();
        Notificacion guardada = repository.findById(id).orElseThrow();

        assertEquals(TipoNotificacion.TURNOS, guardada.getTipo());
        assertEquals("Turno confirmado", guardada.getTitulo());
        assertEquals("Tu turno quedó confirmado para el viernes.", guardada.getMensaje());
        assertNotNull(guardada.getFechaCreacion());
        assertFalse(guardada.isLeida());
        assertEquals(ana.getId(), guardada.getUsuario().getId());
    }

    @Test
    void soloDevuelveNotificacionesDelUsuarioAutenticado() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        guardarNotificacion(ana, "De Ana", LocalDateTime.now());
        guardarNotificacion(beto, "De Beto", LocalDateTime.now());

        Page<Notificacion> deAna = repository.listarPorUsuario("ana@example.com", null, ORDEN);
        Page<Notificacion> deBeto = repository.listarPorUsuario("beto@example.com", null, ORDEN);

        assertEquals(List.of("De Ana"),
                deAna.getContent().stream().map(Notificacion::getTitulo).toList());
        assertEquals(List.of("De Beto"),
                deBeto.getContent().stream().map(Notificacion::getTitulo).toList());
    }

    @Test
    void filtraPorEstadoDeLectura() {
        Usuario ana = guardarUsuario("ana@example.com");
        guardarNotificacion(ana, "Leída", LocalDateTime.now().minusDays(2));
        Notificacion pendiente = guardarNotificacion(ana, "Pendiente", LocalDateTime.now());

        Page<Notificacion> leidas =
                repository.listarPorUsuario("ana@example.com", true, ORDEN);
        Page<Notificacion> noLeidas =
                repository.listarPorUsuario("ana@example.com", false, ORDEN);
        Page<Notificacion> todas =
                repository.listarPorUsuario("ana@example.com", null, ORDEN);

        assertEquals(List.of("Leída"), leidas.getContent().stream()
                .map(Notificacion::getTitulo).toList());
        assertEquals(List.of("Pendiente"), noLeidas.getContent().stream()
                .map(Notificacion::getTitulo).toList());
        assertEquals(2, todas.getTotalElements());
        assertEquals(pendiente.getId(), noLeidas.getContent().getFirst().getId());
    }

    @Test
    void paginaOrdenadoDeLaMasNuevaALaMasVieja() {
        Usuario ana = guardarUsuario("ana@example.com");
        guardarNotificacion(ana, "Vieja", LocalDateTime.now().minusDays(3));
        guardarNotificacion(ana, "Intermedia", LocalDateTime.now().minusDays(2));
        guardarNotificacion(ana, "Nueva", LocalDateTime.now().minusDays(1));

        Page<Notificacion> primera = repository.listarPorUsuario(
                "ana@example.com", null, PageRequest.of(0, 2));
        Page<Notificacion> segunda = repository.listarPorUsuario(
                "ana@example.com", null, PageRequest.of(1, 2));

        assertEquals(3, primera.getTotalElements());
        assertEquals(2, primera.getTotalPages());
        assertEquals(List.of("Nueva", "Intermedia"), primera.getContent().stream()
                .map(Notificacion::getTitulo).toList());
        assertEquals(List.of("Vieja"), segunda.getContent().stream()
                .map(Notificacion::getTitulo).toList());
    }

    @Test
    void paginaDiezPorCategoriaYUsuarioConOrdenEstable() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        LocalDateTime fecha = LocalDateTime.of(2026, 11, 1, 10, 0);
        for (int i = 0; i < 12; i++) {
            guardarNotificacion(ana, "Turno " + i, fecha.plusMinutes(i / 3),
                    TipoNotificacion.TURNOS, i % 2 == 0);
            guardarNotificacion(beto, "Turno ajeno " + i, fecha.plusDays(1),
                    TipoNotificacion.TURNOS, false);
        }
        guardarNotificacion(ana, "Solicitud", fecha.plusDays(2), TipoNotificacion.SOLICITUDES, false);
        entityManager.clear();

        var primera = service.listar(ana.getEmail(), TipoNotificacion.TURNOS, null, 0, 50);
        var segunda = service.listar(ana.getEmail(), TipoNotificacion.TURNOS, null, 1, 50);
        assertEquals(10, primera.getTamano());
        assertEquals(2, primera.getTotalPaginas());
        assertEquals(12, primera.getTotalElementos());
        assertEquals(IntStream.iterate(11, i -> i - 1).limit(10).mapToObj(i -> "Turno " + i).toList(),
                primera.getContenido().stream().map(NotificacionDTO::getTitulo).toList());
        assertEquals(List.of("Turno 1", "Turno 0"),
                segunda.getContenido().stream().map(NotificacionDTO::getTitulo).toList());
        assertFalse(segunda.getContenido().getFirst().isLeida());
        assertTrue(segunda.getContenido().getLast().isLeida());
        assertEquals(7, primera.getNoLeidas());
        assertEquals("Solicitud", service.listar(ana.getEmail(), null, 0, 10).getContenido().getFirst().getTitulo());
        assertTrue(service.listar(ana.getEmail(), TipoNotificacion.RESENAS, null, 0, 10).getContenido().isEmpty());
    }

    @Test
    void guardaYDetectaClaveEventoPorUsuario() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");

        Notificacion n = new Notificacion();
        n.setUsuario(ana);
        n.setTipo(TipoNotificacion.TURNOS);
        n.setTitulo("Turno confirmado");
        n.setMensaje("Tu turno fue confirmado.");
        n.setLeida(false);
        n.setDestinoTipo(TipoDestinoNotificacion.TURNO);
        n.setDestinoId(41);
        n.setSucursalId(7);
        n.setClaveEvento("TURNO:41:CONFIRMADO");
        repository.saveAndFlush(n);
        entityManager.clear();

        assertTrue(repository.existsByUsuarioEmailAndClaveEvento("ana@example.com", "TURNO:41:CONFIRMADO"));
        assertFalse(repository.existsByUsuarioEmailAndClaveEvento("beto@example.com", "TURNO:41:CONFIRMADO"));
        assertEquals(1, repository.count());
        Notificacion guardada = repository.findAll().get(0);
        assertEquals("TURNO:41:CONFIRMADO", guardada.getClaveEvento());
        assertEquals(TipoDestinoNotificacion.TURNO, guardada.getDestinoTipo());
        assertEquals(Integer.valueOf(41), guardada.getDestinoId());
        assertEquals(Integer.valueOf(7), guardada.getSucursalId());
    }

    @Test
    void filtraPorTipoYEstadoCombinados() {
        Usuario ana = guardarUsuario("ana@example.com");
        guardarNotificacion(ana, "Reserva pendiente", LocalDateTime.now(),
                TipoNotificacion.TURNOS, false);
        guardarNotificacion(ana, "Reserva le?da", LocalDateTime.now(),
                TipoNotificacion.TURNOS, true);
        guardarNotificacion(ana, "Solicitud pendiente", LocalDateTime.now(),
                TipoNotificacion.SOLICITUDES, false);

        Page<Notificacion> reservasNoLeidas = repository.listarPorUsuario(
                "ana@example.com", TipoNotificacion.TURNOS, false, ORDEN);
        Page<Notificacion> pagosLeidos = repository.listarPorUsuario(
                "ana@example.com", TipoNotificacion.TURNOS, true, ORDEN);

        assertEquals(List.of("Reserva pendiente"), reservasNoLeidas.getContent().stream()
                .map(Notificacion::getTitulo).toList());
        assertEquals(1, pagosLeidos.getTotalElements());
    }

    @Test
    void encuentraUnaNotificacionSoloSiPerteneceAlUsuario() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        Integer id = guardarNotificacion(ana, "De Ana", LocalDateTime.now()).getId();

        assertEquals(id, repository.findByIdAndUsuarioEmail(id, "ana@example.com")
                .orElseThrow().getId());
        assertTrue(repository.findByIdAndUsuarioEmail(id, "beto@example.com").isEmpty());
    }

    @Test
    void marcaTodasLasNoLeidasDelUsuarioYRespetaElTipo() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        guardarNotificacion(ana, "Reserva 1", LocalDateTime.now(), TipoNotificacion.TURNOS, false);
        guardarNotificacion(ana, "Reserva 2", LocalDateTime.now(), TipoNotificacion.TURNOS, false);
        guardarNotificacion(ana, "Solicitud pendiente", LocalDateTime.now(), TipoNotificacion.SOLICITUDES, false);
        guardarNotificacion(beto, "De Beto", LocalDateTime.now(), TipoNotificacion.TURNOS, false);

        assertEquals(2, repository.marcarTodasLeidas("ana@example.com", TipoNotificacion.TURNOS));
        entityManager.clear();

        assertEquals(1, repository.contarNoLeidas("ana@example.com"));
        assertEquals(1, repository.contarNoLeidas("beto@example.com"));
        assertEquals(List.of("Solicitud pendiente"), repository.listarPorUsuario(
                "ana@example.com", null, false, ORDEN).getContent().stream()
                .map(Notificacion::getTitulo).toList());
    }

    @Test
    void cuentaSoloLasNoLeidasDelUsuario() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        guardarNotificacion(ana, "Ana pendiente", LocalDateTime.now());
        guardarNotificacion(ana, "Ana leída", LocalDateTime.now());
        guardarNotificacion(beto, "Beto pendiente", LocalDateTime.now());

        assertEquals(1, repository.contarNoLeidas("ana@example.com"));
        assertEquals(1, repository.contarNoLeidas("beto@example.com"));
        assertEquals(0, repository.contarNoLeidas("nadie@example.com"));
    }

    private Usuario guardarUsuario(String email) {
        return usuarioRepository.saveAndFlush(new Usuario("Ana", "Paz", email, "hash"));
    }

    private Notificacion guardarNotificacion(Usuario usuario, String titulo, LocalDateTime fecha) {
        return guardarNotificacion(usuario, titulo, fecha, TipoNotificacion.SOLICITUDES,
                titulo.contains("leída") || titulo.equals("Leída"));
    }

    private Notificacion guardarNotificacionConDestino(Usuario usuario, String titulo,
                                                       TipoNotificacion tipo,
                                                       TipoDestinoNotificacion destinoTipo,
                                                       Integer destinoId, boolean leida) {
        Notificacion notificacion = guardarNotificacion(usuario, titulo, LocalDateTime.now(),
                tipo, leida);
        notificacion.setDestinoTipo(destinoTipo);
        notificacion.setDestinoId(destinoId);
        return repository.saveAndFlush(notificacion);
    }

    private Notificacion guardarNotificacion(Usuario usuario, String titulo, LocalDateTime fecha,
                                             TipoNotificacion tipo, boolean leida) {
        Notificacion notificacion = new Notificacion();
        notificacion.setUsuario(usuario);
        notificacion.setTipo(tipo);
        notificacion.setTitulo(titulo);
        notificacion.setMensaje("Mensaje de " + titulo);
        notificacion.setFechaCreacion(fecha);
        notificacion.setLeida(leida);
        return repository.saveAndFlush(notificacion);
    }
}
