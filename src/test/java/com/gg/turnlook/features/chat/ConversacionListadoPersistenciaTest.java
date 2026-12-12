package com.gg.turnlook.features.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

@DataJpaTest(showSql = false, properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class ConversacionListadoPersistenciaTest {

    private static final LocalDateTime AHORA = LocalDateTime.now().withNano(0);
    private static final String FOTO = "https://res.cloudinary.com/appointmee/sucursal.webp";

    @Autowired private EntityManager em;
    @Autowired private ConversacionRepository conversaciones;
    @Autowired private ConversacionParticipanteRepository participantes;
    private ConversacionService service;
    private Usuario cliente;
    private Usuario profesional;
    private Servicio servicio;

    @BeforeEach
    void crearDatosComunes() {
        var acceso = new ChatAccesoService(conversaciones, participantes);
        service = new ConversacionService(conversaciones, null, null, null, acceso, new ChatMapper());
        cliente = new Usuario("Ana", "Cliente", "ana@example.com", "hash");
        profesional = new Usuario("Luis", "Profesional", "luis@example.com", "hash");
        em.persist(cliente);
        em.persist(profesional);
        Imagen foto = new Imagen();
        foto.setUrl(FOTO);
        em.persist(foto);
        Sucursal sucursal = new Sucursal();
        sucursal.setNombre("Sucursal Centro");
        sucursal.setDireccion("Dirección de prueba");
        sucursal.setDescripcion("Sucursal de prueba");
        sucursal.setHoraApertura(LocalTime.of(9, 0));
        sucursal.setHoraCierre(LocalTime.of(18, 0));
        sucursal.setFotoPerfil(foto);
        em.persist(sucursal);
        servicio = new Servicio("Corte", "Servicio de prueba", 30, BigDecimal.TEN, sucursal);
        em.persist(servicio);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 5, 6, 12})
    void paginaEnBaseDeDatosYDevuelveElTotal(int total) {
        List<Integer> esperados = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            esperados.add(crearConversacion(cliente, AHORA, EstadoTurno.CONFIRMADO).getId());
        }
        // Conversaciones con la misma fecha desempatan por ID, aun entre páginas.
        Collections.reverse(esperados);
        em.flush();
        em.clear();

        int totalPaginas = (total + 4) / 5;
        for (int pagina = 0; pagina < Math.max(1, totalPaginas); pagina++) {
            var resultado = service.listar(cliente.getEmail(), pagina);
            assertEquals(total, resultado.getTotalElements());
            assertEquals(totalPaginas, resultado.getTotalPages());
            assertEquals(pagina, resultado.getNumber());
            assertEquals(5, resultado.getSize());
            assertEquals(esperados.subList(pagina * 5, Math.min(pagina * 5 + 5, total)),
                    resultado.getContent().stream().map(ConversacionResumenDTO::getId).toList());
        }
    }

    @Test
    void ordenaPorActividadYCuentaNoLeidosInclusoFueraDePagina() {
        Conversacion activa = crearConversacion(cliente, AHORA.minusDays(8), EstadoTurno.CONFIRMADO);
        Conversacion nuevaSinMensajes = crearConversacion(cliente, AHORA.minusMinutes(1), null);
        for (int i = 0; i < 4; i++) {
            crearConversacion(cliente, AHORA.minusHours(i + 1), EstadoTurno.CONFIRMADO);
        }
        Conversacion antigua = crearConversacion(cliente, AHORA.minusDays(2), EstadoTurno.REALIZADO);
        Conversacion cerrada = crearConversacion(cliente, AHORA.minusDays(4), EstadoTurno.REALIZADO);
        Conversacion cancelada = crearConversacion(cliente, AHORA, EstadoTurno.CANCELADO);
        Usuario ajeno = new Usuario("Otra", "Persona", "otra@example.com", "hash");
        em.persist(ajeno);
        Conversacion ajena = crearConversacion(ajeno, AHORA, EstadoTurno.CONFIRMADO);
        agregarMensaje(antigua, profesional, AHORA.minusDays(2));
        agregarMensaje(cerrada, profesional, AHORA.minusMinutes(1));
        agregarMensaje(cancelada, profesional, AHORA);
        agregarMensaje(ajena, profesional, AHORA);
        Mensaje leido = agregarMensaje(activa, profesional, AHORA.minusMinutes(3));
        participantes.findByConversacionIdAndUsuarioEmail(activa.getId(), cliente.getEmail())
                .orElseThrow().setUltimoMensajeLeidoId(leido.getId());
        agregarMensaje(activa, profesional, AHORA.minusMinutes(2));
        agregarMensaje(activa, cliente, AHORA);
        em.flush();
        em.clear();

        var pagina = service.listar(cliente.getEmail(), 0);
        assertEquals(7, pagina.getTotalElements());
        var primera = pagina.getContent().getFirst();
        assertEquals(activa.getId(), primera.getId());
        assertEquals("hola", primera.getUltimoMensaje());
        assertEquals(FOTO, primera.getSucursalFotoPerfil());
        assertEquals("Sucursal Centro", primera.getSucursalNombre());
        assertEquals("Corte", primera.getServicioNombre());
        assertEquals(cliente.getId(), primera.getClienteId());
        assertEquals("Ana Cliente", primera.getClienteNombre());
        assertEquals(profesional.getId(), primera.getProfesionalId());
        assertEquals("Luis Profesional", primera.getProfesionalNombre());
        assertEquals(1, primera.getNoLeidos());
        var segunda = pagina.getContent().get(1);
        assertEquals(nuevaSinMensajes.getId(), segunda.getId());
        assertNull(segunda.getProfesionalId());
        assertNull(segunda.getClienteNombre());
        assertNull(segunda.getServicioNombre());
        assertNull(segunda.getUltimoMensajeFecha());
        assertEquals(2, service.contarNoLeidos(cliente.getEmail()));
        assertEquals(antigua.getId(), service.obtenerResumen(antigua.getId(), cliente.getEmail()).getId());
        assertTrue(conversaciones.buscarResumenVisible(
                ajena.getId(), cliente.getEmail(), AHORA.minusDays(3)).isEmpty());
    }

    private Conversacion crearConversacion(Usuario solicitante, LocalDateTime fecha, EstadoTurno estado) {
        Conversacion conversacion = new Conversacion();
        conversacion.setSucursal(servicio.getSucursal());
        conversacion.setCliente(solicitante);
        conversacion.setFechaCreacion(fecha);
        if (estado != null) {
            Turno turno = new Turno(fecha, solicitante, profesional, servicio);
            turno.setFechaReserva(fecha.minusDays(1));
            turno.setEstado(estado);
            em.persist(turno);
            conversacion.setTurno(turno);
        }
        em.persist(conversacion);
        new ChatAccesoService(conversaciones, participantes).crearParticipantes(conversacion, solicitante, profesional);
        return conversacion;
    }

    private Mensaje agregarMensaje(Conversacion conversacion, Usuario autor, LocalDateTime fecha) {
        Mensaje mensaje = new Mensaje();
        mensaje.setConversacion(conversacion);
        mensaje.setAutor(autor);
        mensaje.setContenido("hola");
        mensaje.setClienteMensajeId(UUID.randomUUID());
        mensaje.setFechaCreacion(fecha);
        em.persist(mensaje);
        conversacion.setUltimoMensajeId(mensaje.getId());
        return mensaje;
    }
}
