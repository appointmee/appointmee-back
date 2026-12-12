package com.gg.turnlook.features.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.servicio.Servicio;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.categoria.Categoria;
import com.gg.turnlook.features.sucursal.categoria.ECategoria;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class ConversacionDetallePersistenciaTest {

    @Autowired private EntityManager entityManager;
    @Autowired private ConversacionRepository conversaciones;
    @Autowired private ConversacionParticipanteRepository participantes;

    @Test
    void cargaDatosDelEncabezadoSinConsultasAlMapearElDetalle() {
        Usuario cliente = new Usuario("Ana", "Cliente", "ana@example.com", "hash");
        Usuario profesional = new Usuario("Luis", "Profesional", "luis@example.com", "hash");
        entityManager.persist(cliente);
        entityManager.persist(profesional);

        String urlFoto = "https://res.cloudinary.com/appointmee/sucursal.webp";
        Imagen foto = new Imagen();
        foto.setUrl(urlFoto);
        entityManager.persist(foto);
        Categoria categoria = new Categoria(ECategoria.SPA);
        entityManager.persist(categoria);
        Sucursal sucursal = new Sucursal();
        sucursal.setNombre("Sucursal Centro");
        sucursal.setDireccion("Dirección de prueba");
        sucursal.setDescripcion("Sucursal de prueba");
        sucursal.setHoraApertura(LocalTime.of(9, 0));
        sucursal.setHoraCierre(LocalTime.of(18, 0));
        sucursal.setCategoria(categoria);
        sucursal.setFotoPerfil(foto);
        entityManager.persist(sucursal);

        Servicio servicio = new Servicio("Corte", "Servicio de prueba", 30, BigDecimal.TEN, sucursal);
        entityManager.persist(servicio);
        Turno turno = new Turno(LocalDateTime.now(), cliente, profesional, servicio);
        entityManager.persist(turno);

        Conversacion conversacion = new Conversacion();
        conversacion.setSucursal(sucursal);
        conversacion.setTurno(turno);
        conversacion.setCliente(cliente);
        entityManager.persist(conversacion);
        new ChatAccesoService(conversaciones, participantes)
                .crearParticipantes(conversacion, cliente, profesional);
        entityManager.flush();
        entityManager.clear();

        var estadisticas = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        Conversacion cargada = conversaciones.findDetalleById(conversacion.getId()).orElseThrow();
        List<ConversacionParticipante> integrantes = participantes.findByConversacionId(conversacion.getId());
        long consultasAntesDelMapeo = estadisticas.getPrepareStatementCount();

        var detalle = new ChatMapper().aDetalle(cargada, integrantes);

        assertEquals(urlFoto, detalle.getSucursalFotoPerfil());
        assertEquals("Corte", detalle.getServicioNombre());
        assertEquals("Ana Cliente", detalle.getClienteNombre());
        assertEquals("Luis Profesional", detalle.getProfesionalNombre());
        assertEquals(2, detalle.getParticipantes().size());
        assertEquals(consultasAntesDelMapeo, estadisticas.getPrepareStatementCount());
    }
}
