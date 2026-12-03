package com.gg.turnlook.features.solicitud;





/**
 * Estados compartidos por las solicitudes de empleador y de empleado.
 * Solo PENDIENTE permite resolver la solicitud; los otros dos son estados finales.
 */
public enum EstadoSolicitud {

    /** Solicitud creada, todavía no aprobada ni rechazada. */
    PENDIENTE,
    /** Solicitud resuelta sin otorgar lo pedido; habilita enviar una nueva. */
    RECHAZADA,
    /** Solicitud resuelta favorablemente: otorga el rol o vincula al empleado. */
    APROBADA

}



