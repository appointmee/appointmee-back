package com.gg.turnlook.features.turno.event;

/**
 * Evento de dominio emitido cuando el pago de un turno es rechazado por el proveedor.
 *
 * <p>La liquidación se suscribe para devolver el importe capturado, si existiera,
 * pasando primero por {@code REFUND_PENDING}.</p>
 *
 * @param turnoId identificador del turno cuyo pago fue rechazado
 */
public record PagoRechazadoEvent(Integer turnoId) {
}
