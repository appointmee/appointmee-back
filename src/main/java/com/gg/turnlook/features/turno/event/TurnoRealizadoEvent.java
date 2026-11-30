package com.gg.turnlook.features.turno.event;

/**
 * Evento de dominio emitido cuando un turno pasa a {@code REALIZADO}.
 *
 * <p>La liquidación hacia la sucursal se suscribe a este evento: el importe capturado
 * deja de estar retenido y se genera la orden de pago correspondiente.</p>
 *
 * @param turnoId identificador del turno recién finalizado
 */
public record TurnoRealizadoEvent(Integer turnoId) {
}
