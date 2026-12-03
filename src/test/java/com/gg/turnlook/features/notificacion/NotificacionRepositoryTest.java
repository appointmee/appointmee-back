package com.gg.turnlook.features.notificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class NotificacionRepositoryTest {

    @Autowired private NotificacionRepository repository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private EntityManager entityManager;

    private static final Pageable ORDEN = PageRequest.of(0, 10);

    @Test
    void persisteTipoTituloMensajeFechaYEstado() {
        Usuario ana = guardarUsuario("ana@example.com");

        Notificacion notificacion = new Notificacion();
        notificacion.setUsuario(ana);
        notificacion.setTipo(TipoNotificacion.RESERVA);
        notificacion.setTitulo("Turno confirmado");
        notificacion.setMensaje("Tu turno quedó confirmado para el viernes.");
        notificacion.setLeida(false);
        Integer id = repository.saveAndFlush(notificacion).getId();

        entityManager.clear();
        Notificacion guardada = repository.findById(id).orElseThrow();

        assertEquals(TipoNotificacion.RESERVA, guardada.getTipo());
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
    void filtraPorTipoYEstadoCombinados() {
        Usuario ana = guardarUsuario("ana@example.com");
        guardarNotificacion(ana, "Reserva pendiente", LocalDateTime.now(),
                TipoNotificacion.RESERVA, false);
        guardarNotificacion(ana, "Reserva leída", LocalDateTime.now(),
                TipoNotificacion.RESERVA, true);
        guardarNotificacion(ana, "Pago pendiente", LocalDateTime.now(),
                TipoNotificacion.PAGO, false);

        Page<Notificacion> reservasNoLeidas = repository.listarPorUsuario(
                "ana@example.com", TipoNotificacion.RESERVA, false, ORDEN);
        Page<Notificacion> pagosLeidos = repository.listarPorUsuario(
                "ana@example.com", TipoNotificacion.PAGO, true, ORDEN);

        assertEquals(List.of("Reserva pendiente"), reservasNoLeidas.getContent().stream()
                .map(Notificacion::getTitulo).toList());
        assertEquals(0, pagosLeidos.getTotalElements());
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
        guardarNotificacion(ana, "Reserva 1", LocalDateTime.now(), TipoNotificacion.RESERVA, false);
        guardarNotificacion(ana, "Reserva 2", LocalDateTime.now(), TipoNotificacion.RESERVA, false);
        guardarNotificacion(ana, "Pago pendiente", LocalDateTime.now(), TipoNotificacion.PAGO, false);
        guardarNotificacion(beto, "De Beto", LocalDateTime.now(), TipoNotificacion.RESERVA, false);

        assertEquals(2, repository.marcarTodasLeidas("ana@example.com", TipoNotificacion.RESERVA));
        entityManager.clear();

        assertEquals(1, repository.contarNoLeidas("ana@example.com"));
        assertEquals(1, repository.contarNoLeidas("beto@example.com"));
        assertEquals(List.of("Pago pendiente"), repository.listarPorUsuario(
                "ana@example.com", null, false, ORDEN).getContent().stream()
                .map(Notificacion::getTitulo).toList());
    }

    @Test
    void marcaSoloLosMensajesNoLeidosDeLaConversacionDelUsuario() {
        Usuario ana = guardarUsuario("ana@example.com");
        Usuario beto = guardarUsuario("beto@example.com");
        guardarNotificacionConDestino(ana, "Mensaje chat 31", TipoNotificacion.MENSAJE,
                TipoDestinoNotificacion.CONVERSACION, 31, false);
        guardarNotificacionConDestino(ana, "Mensaje chat 32", TipoNotificacion.MENSAJE,
                TipoDestinoNotificacion.CONVERSACION, 32, false);
        guardarNotificacionConDestino(ana, "Reserva turno 31", TipoNotificacion.RESERVA,
                TipoDestinoNotificacion.TURNO, 31, false);
        guardarNotificacionConDestino(beto, "Mensaje ajeno", TipoNotificacion.MENSAJE,
                TipoDestinoNotificacion.CONVERSACION, 31, false);

        assertEquals(1, repository.marcarLeidasDeConversacion("ana@example.com",
                TipoNotificacion.MENSAJE, TipoDestinoNotificacion.CONVERSACION, 31));
        entityManager.clear();

        assertEquals(2, repository.contarNoLeidas("ana@example.com"));
        assertEquals(1, repository.contarNoLeidas("beto@example.com"));
        assertEquals(List.of("Mensaje chat 31"), repository.listarPorUsuario(
                "ana@example.com", TipoNotificacion.MENSAJE, true, ORDEN).getContent().stream()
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
        return guardarNotificacion(usuario, titulo, fecha, TipoNotificacion.SISTEMA,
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
