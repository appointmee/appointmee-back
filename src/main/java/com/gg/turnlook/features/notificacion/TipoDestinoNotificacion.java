package com.gg.turnlook.features.notificacion;

/**
 * Recurso concreto al que apunta una notificación al abrirla.
 * Define cómo interpretar el {@code destinoId}.
 */
public enum TipoDestinoNotificacion {
    /** {@code destinoId} es el id del turno. */
    TURNO,
    /** {@code destinoId} es el id de la solicitud de empleador. */
    SOLICITUD,
    /** {@code destinoId} es el id de una invitación de empleado. */
    SOLICITUD_EMPLEADO
}
