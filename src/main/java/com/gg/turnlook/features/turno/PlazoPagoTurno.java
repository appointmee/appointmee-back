package com.gg.turnlook.features.turno;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Regla única para el plazo de acreditación de un turno pendiente.
 *
 * <p>La comparación de fechas se hace en la zona horaria de la aplicación, que es la
 * misma que usan las fechas locales persistidas en {@code Turno}.</p>
 */
public final class PlazoPagoTurno {

    /** Plazo cuando el día local del turno coincide con el de la reserva. */
    public static final int MINUTOS_MISMO_DIA = 10;
    /** Plazo cuando el turno se reserva en un día distinto al de su realización. */
    public static final int MINUTOS_OTRO_DIA = 20;

    private static final ZoneId ZONA_HORARIA = ZoneId.systemDefault();

    private PlazoPagoTurno() {
    }

    /**
     * @return zona usada para interpretar las fechas locales de {@code Turno} y el reloj del plazo.
     */
    public static ZoneId zonaHoraria() {
        return ZONA_HORARIA;
    }

    /**
     * @return hora actual en la zona de la aplicación, comparable con las fechas persistidas.
     */
    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA_HORARIA);
    }

    /**
     * Determina el plazo comparando el día local del turno con el de su reserva.
     *
     * @param fechaHora    inicio del turno
     * @param fechaReserva momento en que se creó la reserva
     * @return 10 minutos si ambas fechas caen en el mismo día local; 20 en caso
     *         contrario, también cuando alguna de las dos falta
     */
    public static int minutos(LocalDateTime fechaHora, LocalDateTime fechaReserva) {
        if (fechaHora == null || fechaReserva == null) {
            return MINUTOS_OTRO_DIA;
        }
        LocalDate diaTurno = fechaHora.atZone(ZONA_HORARIA).toLocalDate();
        LocalDate diaReserva = fechaReserva.atZone(ZONA_HORARIA).toLocalDate();
        return diaTurno.equals(diaReserva) ? MINUTOS_MISMO_DIA : MINUTOS_OTRO_DIA;
    }
}
