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

    public static final int MINUTOS_MISMO_DIA = 10;
    public static final int MINUTOS_OTRO_DIA = 20;

    private static final ZoneId ZONA_HORARIA = ZoneId.systemDefault();

    private PlazoPagoTurno() {
    }

    public static ZoneId zonaHoraria() {
        return ZONA_HORARIA;
    }

    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA_HORARIA);
    }

    /** 10 minutos si el turno es el mismo día de la reserva; 20 en caso contrario. */
    public static int minutos(LocalDateTime fechaHora, LocalDateTime fechaReserva) {
        if (fechaHora == null || fechaReserva == null) {
            return MINUTOS_OTRO_DIA;
        }
        LocalDate diaTurno = fechaHora.atZone(ZONA_HORARIA).toLocalDate();
        LocalDate diaReserva = fechaReserva.atZone(ZONA_HORARIA).toLocalDate();
        return diaTurno.equals(diaReserva) ? MINUTOS_MISMO_DIA : MINUTOS_OTRO_DIA;
    }
}
