package com.gg.turnlook.features.turno;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PlazoPagoTurnoTest {

    @Test
    void mismoDiaLocalUsaDiezMinutos() {
        LocalDate hoy = LocalDate.now(PlazoPagoTurno.zonaHoraria());
        LocalDateTime reserva = hoy.atTime(9, 15);
        LocalDateTime turno = hoy.atTime(15, 30);

        assertEquals(10, PlazoPagoTurno.minutos(turno, reserva));
    }

    @Test
    void otroDiaLocalUsaVeinteMinutos() {
        LocalDate hoy = LocalDate.now(ZoneId.systemDefault());
        LocalDateTime reserva = hoy.atTime(23, 50);
        LocalDateTime turno = hoy.plusDays(1).atTime(0, 30);

        assertEquals(20, PlazoPagoTurno.minutos(turno, reserva));
    }

    @Test
    void fechasAusentesUsanElPlazoLargo() {
        assertEquals(20, PlazoPagoTurno.minutos(null, LocalDateTime.now()));
        assertEquals(20, PlazoPagoTurno.minutos(LocalDateTime.now(), null));
    }
}
