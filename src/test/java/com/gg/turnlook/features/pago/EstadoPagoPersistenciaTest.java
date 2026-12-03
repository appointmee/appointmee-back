package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:estado-pago-persistencia;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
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
    "cloudinary.api-secret=test"
})
class EstadoPagoPersistenciaTest {

    @Autowired
    private TurnoRepository turnoRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    void actualizaElEstadoSoloSiCoincideElEstadoEsperado() {
        Turno turno = new Turno();
        turno.setFechaHora(LocalDateTime.now().plusDays(1));
        turno.setFechaReserva(LocalDateTime.now());
        turno.setEstado(EstadoTurno.PENDIENTE);
        turnoRepository.saveAndFlush(turno);

        assertEquals(1, turnoRepository.actualizarEstadoSiEs(
                turno.getId(), List.of(EstadoTurno.PENDIENTE), EstadoTurno.CONFIRMADO));
        assertEquals(0, turnoRepository.actualizarEstadoSiEs(
                turno.getId(), List.of(EstadoTurno.PENDIENTE), EstadoTurno.PAGO_RECHAZADO));

        entityManager.clear();
        assertEquals(EstadoTurno.CONFIRMADO,
                turnoRepository.findById(turno.getId()).orElseThrow().getEstado());
    }
}
