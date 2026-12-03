package com.gg.turnlook.features.notificacion;

/**
 * Entidad concreta a la que lleva una notificación al abrirla.
 * Define cómo interpretar el {@code destinoId} almacenado con la notificación.
 */
public enum TipoDestinoNotificacion {
    /** {@code destinoId} es el id del turno. */
    TURNO,
    /** {@code destinoId} es el id del turno cuyo pago se resolvió. */
    PAGO,
    /** {@code destinoId} es el id de la solicitud de empleador. */
    SOLICITUD,
    /** {@code destinoId} es el id de la conversación; la sucursal no se incluye. */
    CONVERSACION
}
