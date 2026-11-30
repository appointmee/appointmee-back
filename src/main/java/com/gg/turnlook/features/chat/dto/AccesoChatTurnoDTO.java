package com.gg.turnlook.features.chat.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Acceso al chat desde el detalle de un turno (US-CHAT-05 / SCRUM-334).
 *
 * <p>El backend resuelve la conversación y decide si el usuario autenticado es
 * una de las dos partes del turno. Un usuario sin relación no recibe el id ni
 * el contador, para no revelar la existencia del hilo.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AccesoChatTurnoDTO {

    /** Id de la conversación del turno, o nulo si no hay acceso o no existe. */
    private Integer conversacionId;
    /**
     * {@code true} solo para el cliente solicitante o el empleado que atiende el turno,
     * con la ventana de interacción abierta. Habilita a crear o reutilizar el chat.
     */
    private boolean puedeAcceder;
    /** Indica si el turno ya tiene una conversación persistida. */
    private boolean tieneConversacion;
    /** Mensajes ajenos posteriores a la marca de lectura del usuario. */
    private long mensajesNoLeidos;
    /** Nombre de la otra parte, para mostrar en la acción del detalle. */
    private String interlocutor;
    /** Rol del usuario en el chat: CLIENTE o EMPLEADO. */
    private String rol;
}
