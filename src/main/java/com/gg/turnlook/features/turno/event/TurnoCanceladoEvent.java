package com.gg.turnlook.features.turno.event;

/**
 * Evento de dominio emitido cuando un turno pasa a {@code CANCELADO}.
 *
 * <p>La liquidación se suscribe para evitar pagos hacia la sucursal y para iniciar el
 * reembolso del importe capturado, cuando lo hubiera.</p>
 *
 * @param turnoId identificador del turno cancelado
 */
public record TurnoCanceladoEvent(Integer turnoId) {
}
