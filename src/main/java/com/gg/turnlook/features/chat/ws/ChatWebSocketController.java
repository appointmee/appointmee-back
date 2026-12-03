package com.gg.turnlook.features.chat.ws;

import com.gg.turnlook.features.chat.MensajeService;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import java.security.Principal;
import lombok.AllArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

/** Entrada STOMP del chat. Persiste antes de reemitir a los participantes. */
@AllArgsConstructor
@Controller
public class ChatWebSocketController {

    private final MensajeService mensajeService;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Persiste el mensaje entrante y reemite el DTO resultante al tema de la conversación.
     * El remitente se toma del principal autenticado por el interceptor STOMP.
     *
     * @param conversacionId conversación destino, extraída del destino STOMP
     * @param dto contenido y UUID de idempotencia
     * @param principal usuario autenticado en la sesión WebSocket
     */
    @MessageMapping("/conversaciones/{conversacionId}/mensajes")
    public void enviar(@DestinationVariable Integer conversacionId,
                       MensajeCrearDTO dto,
                       Principal principal) {
        MensajeResponseDTO mensaje =
                mensajeService.enviar(conversacionId, dto, principal.getName());
        difundir(conversacionId, mensaje);
    }

    /**
     * Procesa el ACK de entrega de un mensaje y reemite su estado actualizado.
     *
     * @param conversacionId conversación del ACK
     * @param mensajeId mensaje confirmado
     * @param principal usuario autenticado en la sesión WebSocket
     */
    @MessageMapping("/conversaciones/{conversacionId}/entregado")
    public void entregado(@DestinationVariable Integer conversacionId,
                          Long mensajeId,
                          Principal principal) {
        MensajeResponseDTO mensaje =
                mensajeService.marcarEntregado(conversacionId, mensajeId, principal.getName());
        difundir(conversacionId, mensaje);
    }

    /**
     * Publica el mensaje en el tema de la conversación para todos los suscriptos.
     * El interceptor ya verificó que cada suscriptor sea participante al aceptar el SUBSCRIBE.
     *
     * @param conversacionId conversación destino del tema
     * @param mensaje mensaje o cambio de estado a difundir
     */
    private void difundir(Integer conversacionId, MensajeResponseDTO mensaje) {
        messagingTemplate.convertAndSend("/topic/conversaciones/" + conversacionId, mensaje);
    }
}
