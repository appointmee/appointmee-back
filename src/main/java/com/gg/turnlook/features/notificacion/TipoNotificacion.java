package com.gg.turnlook.features.notificacion;

/** Categorías de las notificaciones in-app que puede recibir un usuario. */
public enum TipoNotificacion {
    /** Alta, confirmación o finalización de un turno. */
    RESERVA,
    /** Cancelación de un turno. */
    CANCELACION,
    /** Aviso previo a un turno próximo. */
    RECORDATORIO,
    /** Resultado de la operación de cobro de un turno. */
    PAGO,
    /** Avisos generales del sistema, por ejemplo una reseña recibida. */
    SISTEMA,
    /** Resolución de una solicitud para ser empleador. */
    SOLICITUD,
    /** Mensaje nuevo en una conversación, sin exponer su contenido. */
    MENSAJE
}
