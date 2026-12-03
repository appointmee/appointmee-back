package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.chat.dto.AccesoChatTurnoDTO;
import com.gg.turnlook.features.chat.dto.ConversacionCrearDTO;
import com.gg.turnlook.features.chat.dto.ConversacionDetalleDTO;
import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import com.gg.turnlook.features.notificacion.NotificacionService;
import java.util.List;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Fachada del chat: mantiene la API del controller y delega en los servicios
 * de conversaciones y mensajes.
 */
@AllArgsConstructor
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ConversacionService conversacionService;
    private final MensajeService mensajeService;
    private final NotificacionService notificacionService;

    /**
     * Crea (o reutiliza) la conversación de un turno.
     *
     * @param dto identificador del turno
     * @param email email del principal autenticado
     * @return detalle de la conversación con sus participantes
     */
    public ConversacionDetalleDTO crear(ConversacionCrearDTO dto, String email) {
        return conversacionService.crear(dto, email);
    }

    /**
     * Lista los resúmenes de las conversaciones del usuario con la ventana abierta.
     *
     * @param email email del principal autenticado
     * @return resúmenes ordenados por fecha del último mensaje
     */
    public List<ConversacionResumenDTO> listar(String email) {
        return conversacionService.listar(email);
    }

    /**
     * Obtiene el detalle de una conversación verificando pertenencia y ventana vigente.
     *
     * @param conversacionId conversación consultada
     * @param email email del principal autenticado
     * @return detalle con participantes y datos del turno
     */
    public ConversacionDetalleDTO obtener(Integer conversacionId, String email) {
        return conversacionService.obtener(conversacionId, email);
    }

    /**
     * Resuelve si el usuario puede abrir el chat desde el detalle de un turno.
     *
     * @param turnoId turno consultado
     * @param email email del principal autenticado
     * @return conversación, interlocutor y no leídos; sin datos para un tercero
     */
    public AccesoChatTurnoDTO accesoDesdeTurno(Integer turnoId, String email) {
        return conversacionService.accesoDesdeTurno(turnoId, email);
    }

    /**
     * Devuelve el historial solicitado; la paginación y los cursores se resuelven en
     * {@link MensajeService}.
     *
     * @param conversacionId conversación consultada
     * @param beforeId cursor opcional de mensajes anteriores
     * @param afterId cursor opcional de recuperación tras reconexión
     * @param size tamaño solicitado de página, acotado por el servicio
     * @param email email del principal autenticado
     * @return mensajes en el orden solicitado por el cliente
     */
    public List<MensajeResponseDTO> listarMensajes(Integer conversacionId, Long beforeId,
                                                  Long afterId, int size, String email) {
        return mensajeService.listar(conversacionId, beforeId, afterId, size, email);
    }

    /**
     * Persiste un mensaje de forma idempotente y dispara la notificación a la otra parte.
     *
     * @param conversacionId conversación destino
     * @param dto contenido y UUID de idempotencia
     * @param email email del principal autenticado
     * @return mensaje persistido o el ya existente para el mismo UUID
     */
    public MensajeResponseDTO enviar(Integer conversacionId, MensajeCrearDTO dto, String email) {
        return mensajeService.enviar(conversacionId, dto, email);
    }

    /**
     * Registra la marca de lectura del participante hasta el último mensaje del hilo.
     *
     * @param conversacionId conversación consultada
     * @param email email del principal autenticado
     */
    public void marcarLeido(Integer conversacionId, String email) {
        mensajeService.marcarLeido(conversacionId, email);

        // La lectura del chat también cierra los avisos MENSAJE de esa conversación:
        // ambos contadores quedan sincronizados. Es una operación secundaria, por lo
        // que un fallo al notificar no puede deshacer la marca de lectura ya persistida.
        try {
            notificacionService.marcarLeidasDeConversacion(email, conversacionId);
        } catch (Exception ex) {
            log.warn("No se pudieron marcar las notificaciones de la conversación como leídas. "
                    + "La lectura del chat continúa. Causa: {}", ex.getClass().getSimpleName());
        }
    }
}
