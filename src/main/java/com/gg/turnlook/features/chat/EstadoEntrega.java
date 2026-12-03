package com.gg.turnlook.features.chat;

/**
 * Ciclo de entrega de un mensaje dentro del chat.
 *
 * <p>La progresión habitual es ENVIADO → ENTREGADO → LEIDO. La marca de lectura es
 * por participante, por lo que un mensaje también puede pasar directamente de
 * ENVIADO a LEIDO si el destinatario abre el hilo antes de enviar el ACK.</p>
 */
public enum EstadoEntrega {
    /** Persistido por el autor; todavía sin confirmación del destinatario. */
    ENVIADO,
    /** El destinatario recibió el mensaje: consultó el hilo o envió el ACK. */
    ENTREGADO,
    /** El destinatario lo marcó como leído mediante la marca de su participación. */
    LEIDO
}
