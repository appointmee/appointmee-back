package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gg.turnlook.features.pago.Pago;
import com.gg.turnlook.features.pago.PagoRepository;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.SettlementState;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:turno-cancel;DB_CLOSE_DELAY=-1",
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
class TurnoCancelacionAutomaticaTest {

    @Autowired
    private TurnoRepository turnoRepository;

    @Autowired
    private TurnoService turnoService;

    @Autowired
    private PagoRepository pagoRepository;

    @Autowired
    private SucursalRepository sucursalRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private Turno crearTurno(EstadoTurno estado, LocalDateTime fechaHora,
                             LocalDateTime fechaReserva, LocalDateTime fechaModificacionEstado) {
        Turno turno = new Turno();
        turno.setFechaHora(fechaHora);
        turno.setFechaReserva(fechaReserva);
        turno.setEstado(estado);
        turno.setFechaModificacionEstado(fechaModificacionEstado);
        return turnoRepository.saveAndFlush(turno);
    }

    private Sucursal crearSucursal(String nombre, String direccion) {
        Sucursal sucursal = new Sucursal();
        sucursal.setNombre(nombre);
        sucursal.setDireccion(direccion);
        sucursal.setDescripcion("Sucursal de prueba");
        sucursal.setHoraApertura(LocalTime.of(9, 0));
        sucursal.setHoraCierre(LocalTime.of(18, 0));
        return sucursalRepository.saveAndFlush(sucursal);
    }

    private LocalDateTime fechaOtroDia() {
        return LocalDate.now().plusDays(1).atTime(12, 0);
    }

    private LocalDateTime fechaMismoDia() {
        return LocalDate.now().atTime(12, 0);
    }

    private Turno recargar(Integer id) {
        entityManager.clear();
        return turnoRepository.findById(id).orElseThrow();
    }

    @Test
    @Transactional
    void rechazaPendienteDeOtroDiaDespuesDe20Minutos() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaOtroDia(), hace25, hace25);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertTrue(rechazados >= 1);
        Turno actualizado = recargar(turno.getId());
        assertEquals(EstadoTurno.PAGO_RECHAZADO, actualizado.getEstado());
        assertNotNull(actualizado.getFechaModificacionEstado());
    }

    @Test
    @Transactional
    void noRechazaPendienteDeOtroDiaAntesDe20Minutos() {
        LocalDateTime hace15 = LocalDateTime.now().minusMinutes(15);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaOtroDia(), hace15, hace15);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
        assertEquals(EstadoTurno.PENDIENTE, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void rechazaPendienteDelMismoDiaDespuesDe10Minutos() {
        LocalDateTime hace15 = LocalDateTime.now().minusMinutes(15);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaMismoDia(), hace15, hace15);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertTrue(rechazados >= 1);
        assertEquals(EstadoTurno.PAGO_RECHAZADO, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void noRechazaPendienteDelMismoDiaAntesDe10Minutos() {
        LocalDateTime hace5 = LocalDateTime.now().minusMinutes(5);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaMismoDia(), hace5, hace5);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
        assertEquals(EstadoTurno.PENDIENTE, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void pendienteAntiguoSinFechaModificacionUsaFechaCreacion() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaOtroDia(), hace25, null);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertTrue(rechazados >= 1);
        assertEquals(EstadoTurno.PAGO_RECHAZADO, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void pagoAcreditadoAntesDelVencimientoNoSeRechaza() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaOtroDia(), hace25, hace25);
        assertEquals(EstadoTurno.CONFIRMADO, turnoService.setearPagoAprobado(turno.getId()));

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
        assertEquals(EstadoTurno.CONFIRMADO, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void pagoCapturadoConTurnoAunPendienteBloqueaElRechazo() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaOtroDia(), hace25, hace25);
        Pago pago = new Pago();
        pago.setTurno(turno);
        pago.setSucursal(crearSucursal("Sucursal " + turno.getId(), "Av. Test " + turno.getId()));
        pago.setExternalReference("test-" + turno.getId());
        pago.setIdempotencyKey("idempotencia-" + turno.getId());
        pago.setAmount(new BigDecimal("1000"));
        pago.setPaymentState(PaymentState.CAPTURED);
        pago.setSettlementState(SettlementState.HELD_POLICY);
        pagoRepository.saveAndFlush(pago);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
        assertEquals(EstadoTurno.PENDIENTE, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void noRechazaConfirmadoAunqueSeaAntiguo() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        Turno turno = crearTurno(EstadoTurno.CONFIRMADO, fechaOtroDia(), hace25, hace25);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
        assertEquals(EstadoTurno.CONFIRMADO, recargar(turno.getId()).getEstado());
    }

    @Test
    @Transactional
    void excluyeOtrosEstados() {
        LocalDateTime hace25 = LocalDateTime.now().minusMinutes(25);
        crearTurno(EstadoTurno.CANCELADO, fechaOtroDia(), hace25, hace25);
        crearTurno(EstadoTurno.REALIZADO, fechaOtroDia(), hace25, hace25);
        crearTurno(EstadoTurno.PAGO_RECHAZADO, fechaOtroDia(), hace25, hace25);

        int rechazados = turnoService.cancelarTurnosPendientesVencidos();

        assertEquals(0, rechazados);
    }

    @Test
    @Transactional
    void modificacionesDeOtrosCamposNoReinicianContador() {
        LocalDateTime hace15 = LocalDateTime.now().minusMinutes(15);
        Turno turno = crearTurno(EstadoTurno.PENDIENTE, fechaMismoDia(), hace15, hace15);
        LocalDateTime antes = turno.getFechaModificacionEstado();

        turno.setFechaHora(fechaMismoDia().plusHours(1));
        turnoRepository.saveAndFlush(turno);
        entityManager.clear();

        assertEquals(antes.truncatedTo(ChronoUnit.MILLIS),
                turnoRepository.findById(turno.getId()).orElseThrow()
                        .getFechaModificacionEstado().truncatedTo(ChronoUnit.MILLIS));
        turnoService.cancelarTurnosPendientesVencidos();
        assertEquals(EstadoTurno.PAGO_RECHAZADO, recargar(turno.getId()).getEstado());
    }
}
