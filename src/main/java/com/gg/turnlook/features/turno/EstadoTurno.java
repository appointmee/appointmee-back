package com.gg.turnlook.features.turno;




/**
 * Ciclo de vida del turno desde la reserva hasta su cierre.
 *
 * <p>El pago acreditado lleva de PENDIENTE (o de PAGO_RECHAZADO, si se aprueba tarde)
 * a CONFIRMADO. Desde CONFIRMADO, el empleador puede cancelar y la finalización tras
 * la hora estimada lleva a REALIZADO. Las bajas lógicas y los cierres excepcionales
 * cancelan tanto PENDIENTE como CONFIRMADO; REALIZADO y CANCELADO no cambian después.</p>
 */
public enum EstadoTurno {

    /** Reserva persistida sin pago acreditado; su plazo rige {@link PlazoPagoTurno}. */
    PENDIENTE,
    /** Pago acreditado: habilita finalización, cancelación por el empleador y reseña posterior. */
    CONFIRMADO,
    /** Turno finalizado tras su hora de fin estimada; habilita la reseña del cliente. */
    REALIZADO,
    /** Baja por empleador, baja lógica o cierre excepcional; estado final. */
    CANCELADO,
    /** Pago no acreditado (webhook FAILED o vencimiento del plazo); puede confirmarse después. */
    PAGO_RECHAZADO

}


