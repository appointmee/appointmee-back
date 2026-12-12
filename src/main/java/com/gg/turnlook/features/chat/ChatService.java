package com.gg.turnlook.features.chat;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.features.chat.dto.AccesoChatTurnoDTO;
import com.gg.turnlook.features.chat.dto.ConversacionCrearDTO;
import com.gg.turnlook.features.chat.dto.ConversacionDetalleDTO;
import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Fachada del chat: mantiene la API del controller y delega en los servicios
 * de conversaciones y mensajes.
 */
@AllArgsConstructor
@Service
public class ChatService {

    private final ConversacionService conversacionService;
    private final MensajeService mensajeService;

    /**
     * Crea (o reutiliza) la conversaciÃ³n de un turno.
     *
     * @param dto identificador del turno
     * @param email email del principal autenticado
     * @return detalle de la conversaciÃ³n con sus participantes
     */
    public ConversacionDetalleDTO crear(ConversacionCrearDTO dto, String email) {
        return conversacionService.crear(dto, email);
    }

    /**
     * Lista los resÃºmenes de las conversaciones del usuario con la ventana abierta.
     *
     * @param email email del principal autenticado
     * @return resÃºmenes ordenados por fecha del Ãºltimo mensaje
     */
    public PaginaDTO<ConversacionResumenDTO> listar(String email, int pagina) {
        return conversacionService.listar(email, pagina);
    }

    public long contarNoLeidos(String email) {
        return conversacionService.contarNoLeidos(email);
    }

    public ConversacionResumenDTO obtenerResumen(Integer id, String email) {
        return conversacionService.obtenerResumen(id, email);
    }

    /**
     * Obtiene el detalle de una conversaciÃ³n verificando pertenencia y ventana vigente.
     *
     * @param conversacionId conversaciÃ³n consultada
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
     * @return conversaciÃ³n, interlocutor y no leÃ­dos; sin datos para un tercero
     */
    public AccesoChatTurnoDTO accesoDesdeTurno(Integer turnoId, String email) {
        return conversacionService.accesoDesdeTurno(turnoId, email);
    }

    /**
     * Devuelve el historial solicitado; la paginaciÃ³n y los cursores se resuelven en
     * {@link MensajeService}.
     *
     * @param conversacionId conversaciÃ³n consultada
     * @param beforeId cursor opcional de mensajes anteriores
     * @param afterId cursor opcional de recuperaciÃ³n tras reconexiÃ³n
     * @param size tamaÃ±o solicitado de pÃ¡gina, acotado por el servicio
     * @param email email del principal autenticado
     * @return mensajes en el orden solicitado por el cliente
     */
    public List<MensajeResponseDTO> listarMensajes(Integer conversacionId, Long beforeId,
                                                  Long afterId, int size, String email) {
        return mensajeService.listar(conversacionId, beforeId, afterId, size, email);
    }

    /**
     * Persiste un mensaje de forma idempotente y dispara la notificaciÃ³n a la otra parte.
     *
     * @param conversacionId conversaciÃ³n destino
     * @param dto contenido y UUID de idempotencia
     * @param email email del principal autenticado
     * @return mensaje persistido o el ya existente para el mismo UUID
     */
    public MensajeResponseDTO enviar(Integer conversacionId, MensajeCrearDTO dto, String email) {
        return mensajeService.enviar(conversacionId, dto, email);
    }

    /**
     * Registra la marca de lectura del participante hasta el Ãºltimo mensaje del hilo.
     *
     * @param conversacionId conversaciÃ³n consultada
     * @param email email del principal autenticado
     */
        public void marcarLeido(Integer conversacionId, String email) {
        mensajeService.marcarLeido(conversacionId, email);
    }
}
