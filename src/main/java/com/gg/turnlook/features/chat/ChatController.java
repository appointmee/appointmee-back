package com.gg.turnlook.features.chat;

import com.gg.turnlook.common.dto.PaginaDTO;
import com.gg.turnlook.features.chat.dto.AccesoChatTurnoDTO;
import com.gg.turnlook.features.chat.dto.ConversacionCrearDTO;
import com.gg.turnlook.features.chat.dto.ConversacionDetalleDTO;
import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import lombok.AllArgsConstructor;

/**
 * API REST del chat: alta, listado, historial, envío y marca de lectura.
 * El envío y los ACK en tiempo real entran por STOMP (ver {@code ChatWebSocketController});
 * el email de las operaciones siempre se toma del principal JWT.
 */
@AllArgsConstructor
@RestController
@RequestMapping("/conversaciones")
@CrossOrigin(origins = "*")
public class ChatController {

    private final ChatService chatService;

    // Endpoints REST: la identidad del usuario proviene del principal, nunca del cuerpo.

    /**
     * Crea o reutiliza la conversación del turno indicado.
     *
     * @param dto identificador del turno
     * @param email usuario autenticado
     * @return detalle de la conversación
     */
    @PostMapping
    public ResponseEntity<ConversacionDetalleDTO> crear(
            @Valid @RequestBody ConversacionCrearDTO dto,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.crear(dto, email));
    }

    /**
     * Lista los resúmenes de conversaciones del usuario autenticado.
     *
     * @param email usuario autenticado
     * @return resúmenes con contador de no leídos y último mensaje
     */
    @GetMapping
    public ResponseEntity<PaginaDTO<ConversacionResumenDTO>> listar(
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.listar(email, pagina));
    }

    @GetMapping("/no-leidos")
    public ResponseEntity<Long> contarNoLeidos(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.contarNoLeidos(email));
    }

    @GetMapping("/{id}/resumen")
    public ResponseEntity<ConversacionResumenDTO> obtenerResumen(
            @PathVariable("id") Integer id, @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.obtenerResumen(id, email));
    }

    /**
     * Acceso al chat desde el detalle de un turno: solo las dos partes del turno
     * reciben la conversación y su contador de mensajes no leídos.
     *
     * @param turnoId turno consultado
     * @param email usuario autenticado
     * @return acceso resuelto por el backend
     */
    @GetMapping("/turno/{turnoId}/acceso")
    public ResponseEntity<AccesoChatTurnoDTO> accesoDesdeTurno(
            @PathVariable("turnoId") Integer turnoId,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.accesoDesdeTurno(turnoId, email));
    }

    /**
     * Devuelve el detalle de una conversación propia.
     *
     * @param id identificador de la conversación
     * @param email usuario autenticado
     * @return detalle con participantes y datos del turno
     */
    @GetMapping("/{id}")
    public ResponseEntity<ConversacionDetalleDTO> obtener(
            @PathVariable("id") Integer id,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.obtener(id, email));
    }

    /**
     * Devuelve el historial paginado. {@code beforeId} pagina hacia atrás y {@code afterId}
     * recupera mensajes posteriores tras una reconexión; este último tiene prioridad.
     *
     * @param id identificador de la conversación
     * @param beforeId cursor de mensajes anteriores
     * @param afterId cursor de mensajes posteriores
     * @param size tamaño de página, acotado por el servicio
     * @param email usuario autenticado
     * @return mensajes mapeados para el cliente
     */
    @GetMapping("/{id}/mensajes")
    public ResponseEntity<List<MensajeResponseDTO>> listarMensajes(
            @PathVariable("id") Integer id,
            @RequestParam(name = "beforeId", required = false) Long beforeId,
            @RequestParam(name = "afterId", required = false) Long afterId,
            @RequestParam(name = "size", defaultValue = "30") int size,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.listarMensajes(id, beforeId, afterId, size, email));
    }

    /**
     * Envía un mensaje; el UUID del DTO permite al cliente reintentar sin duplicarlo.
     *
     * @param id identificador de la conversación
     * @param dto contenido y UUID de idempotencia
     * @param email usuario autenticado
     * @return mensaje persistido
     */
    @PostMapping("/{id}/mensajes")
    public ResponseEntity<MensajeResponseDTO> enviar(
            @PathVariable("id") Integer id,
            @Valid @RequestBody MensajeCrearDTO dto,
            @AuthenticationPrincipal String email) {
        return ResponseEntity.ok(chatService.enviar(id, dto, email));
    }

    /**
     * Marca la conversación como leída hasta su último mensaje.
     *
     * @param id identificador de la conversación
     * @param email usuario autenticado
     * @return confirmación de la operación
     */
    @PatchMapping("/{id}/leido")
    public ResponseEntity<?> marcarLeido(
            @PathVariable("id") Integer id,
            @AuthenticationPrincipal String email) {
        chatService.marcarLeido(id, email);
        return ResponseEntity.ok().body("Conversación marcada como leída");
    }
}
