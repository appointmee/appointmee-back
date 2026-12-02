package com.gg.turnlook.features.chat.ws;

import com.gg.turnlook.features.chat.MensajeService;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import java.security.Principal;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import com.gg.turnlook.features.notificacion.RealtimeRedisRelay;
import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Controller;

/** Entrada STOMP del chat. Persiste antes de reemitir a los participantes. */
@Controller
public class ChatWebSocketController {

    private final MensajeService mensajeService;
    private final SimpMessagingTemplate messagingTemplate;

    @Autowired(required = false)
    private RealtimeRedisRelay redisRelay;

    @Autowired
    private ObjectMapper objectMapper;

    public ChatWebSocketController(MensajeService mensajeService,
                                   SimpMessagingTemplate messagingTemplate) {
        this.mensajeService = mensajeService;
        this.messagingTemplate = messagingTemplate;
    }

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
        String destino = "/topic/conversaciones/" + conversacionId;
        messagingTemplate.convertAndSend(destino, mensaje);
        if (redisRelay != null) {
            try {
                redisRelay.publishPublic(destino,
                        objectMapper.writeValueAsString(mensaje));
            } catch (Exception ignored) {
                // El mensaje ya está persistido; el outbox/notificación permite recuperar el estado.
            }
        }
    }
}
