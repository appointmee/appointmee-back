package com.gg.turnlook.features.chat;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.chat.dto.MensajeCrearDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import com.gg.turnlook.features.notificacion.NotificacionEventosService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Envío, historial y estados de entrega de mensajes. */
@AllArgsConstructor
@Service
public class MensajeService {

    private final ConversacionRepository conversacionRepo;
    private final MensajeRepository mensajeRepo;
    private final ChatAccesoService acceso;
    private final ChatMapper mapper;
    private final NotificacionEventosService notificacionEventosService;

    /**
     * Devuelve el historial de la conversación. Con {@code afterId} se recupera lo perdido
     * tras una reconexión (orden ascendente); sin él se pagina hacia atrás desde el final
     * y se invierte el resultado para mostrarlo en orden cronológico.
     *
     * <p>Requiere transacción porque la consulta también actualiza estados de entrega:
     * al abrir el hilo, los mensajes ajenos pendientes pasan a ENTREGADO.</p>
     *
     * @param conversacionId conversación consultada
     * @param beforeId cursor opcional: devuelve mensajes anteriores a ese id
     * @param afterId cursor opcional: devuelve mensajes posteriores a ese id
     * @param size tamaño de página solicitado, acotado entre 1 y 100
     * @param email email del principal autenticado
     * @return mensajes mapeados en el orden correspondiente al cursor usado
     */
    @Transactional
    public List<MensajeResponseDTO> listar(Integer conversacionId, Long beforeId, Long afterId,
                                           int size, String email) {
        // La identidad del remitente se toma de la participación persistida, nunca del payload.
        Conversacion conversacion = acceso.buscarConversacion(conversacionId);
        ConversacionParticipante participante = acceso.participante(conversacion.getId(), email);
        acceso.validarVentana(conversacion);

        // Consultar el hilo implica entrega: no hace falta un ACK explícito para saber
        // que el destinatario ya vio los mensajes que seguían en ENVIADO.
        mensajeRepo.marcarEntregados(conversacion.getId(), participante.getUsuario().getId(),
                EstadoEntrega.ENVIADO, EstadoEntrega.ENTREGADO);

        // Un cliente no puede forzar una consulta enorme con el parámetro size.
        int limite = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(0, limite);

        // afterId se usa al reconectar: cursor exclusivo, devuelve lo perdido en orden
        // ascendente para que el cliente pueda reproducirlo tal cual fue enviado.
        if (afterId != null) {
            return mensajeRepo.findByConversacionIdAndIdGreaterThanOrderByIdAsc(
                            conversacion.getId(), afterId, pageable).stream()
                    .map(mapper::aMensaje)
                    .toList();
        }

        List<Mensaje> mensajes = beforeId == null
                ? mensajeRepo.findByConversacionIdOrderByIdDesc(conversacion.getId(), pageable)
                : mensajeRepo.findByConversacionIdAndIdLessThanOrderByIdDesc(
                        conversacion.getId(), beforeId, pageable);

        List<Mensaje> ordenados = new ArrayList<>(mensajes);
        Collections.reverse(ordenados);
        return ordenados.stream().map(mapper::aMensaje).toList();
    }

    /**
     * Persiste un mensaje nuevo o devuelve el existente si el UUID de cliente ya fue usado.
     * Valida contenido, longitud y permisos de participación y ventana antes de escribir.
     *
     * @param conversacionId conversación destino
     * @param dto contenido y UUID de idempotencia generado por el cliente
     * @param email email del principal autenticado
     * @return el mensaje recién creado o el ya persistido ante un reintento
     */
    @Transactional
    public MensajeResponseDTO enviar(Integer conversacionId, MensajeCrearDTO dto, String email) {
        Conversacion conversacion = acceso.buscarConversacion(conversacionId);
        ConversacionParticipante participante = acceso.participante(conversacion.getId(), email);
        acceso.validarVentana(conversacion);

        // Se recorta antes de validar: los espacios sobrantes no cuentan como contenido.
        String contenido = dto.getContenido() == null ? "" : dto.getContenido().trim();
        if (contenido.isEmpty()) {
            throw new BadRequestException("El mensaje no puede estar vacío");
        }
        if (contenido.length() > 2000) {
            throw new BadRequestException("El mensaje no puede superar los 2000 caracteres");
        }
        if (dto.getClienteMensajeId() == null) {
            throw new BadRequestException("Falta el identificador del mensaje");
        }

        // Idempotencia: ante un reintento se devuelve el mensaje ya persistido, sin
        // actualizar el puntero ni generar una segunda notificación.
        return mensajeRepo.findByConversacionIdAndClienteMensajeId(
                        conversacion.getId(), dto.getClienteMensajeId())
                .map(mapper::aMensaje)
                .orElseGet(() -> persistir(conversacion, participante, contenido, dto));
    }

    /**
     * ACK del destinatario: el mensaje ajeno pasa de ENVIADO a ENTREGADO.
     * Es idempotente y no retrocede estados; si el autor confirma su propio mensaje
     * la llamada no hace nada.
     *
     * @param conversacionId conversación del ACK, usada para verificar pertenencia
     * @param mensajeId mensaje confirmado
     * @param email email del principal autenticado
     * @return mensaje con su estado actual
     */
    @Transactional
    public MensajeResponseDTO marcarEntregado(Integer conversacionId, Long mensajeId,
                                              String email) {
        Conversacion conversacion = acceso.buscarConversacion(conversacionId);
        ConversacionParticipante participante = acceso.participante(conversacion.getId(), email);
        acceso.validarVentana(conversacion);

        Mensaje mensaje = mensajeRepo.findById(mensajeId)
                .orElseThrow(() -> new NotFoundException("No se encontró el mensaje"));
        if (!mensaje.getConversacion().getId().equals(conversacion.getId())) {
            throw new BadRequestException("El mensaje no pertenece a la conversación");
        }
        // El autor no confirma sus propios envíos: devuelve el estado sin cambios.
        if (mensaje.getAutor().getId().equals(participante.getUsuario().getId())) {
            return mapper.aMensaje(mensaje);
        }
        if (mensaje.getEstadoEntrega() == EstadoEntrega.ENVIADO) {
            mensaje.setEstadoEntrega(EstadoEntrega.ENTREGADO);
            mensajeRepo.save(mensaje);
        }
        return mapper.aMensaje(mensaje);
    }

    /**
     * Registra la lectura del hilo: avanza la marca individual del participante hasta
     * el último mensaje de la conversación y marca como LEIDO los mensajes ajenos hasta esa cota.
     * La marca es monotónica, por lo que repetir la llamada no puede "desleer" mensajes.
     *
     * @param conversacionId conversación leída
     * @param email email del principal autenticado
     */
    @Transactional
    public void marcarLeido(Integer conversacionId, String email) {
        Conversacion conversacion = acceso.buscarConversacion(conversacionId);
        ConversacionParticipante participante = acceso.participante(conversacion.getId(), email);
        acceso.validarVentana(conversacion);

        // La conversación aporta la cota global; cada participante conserva su propia marca
        // para que el contador de no leídos sea independiente por usuario.
        Long ultimoMensajeId = conversacion.getUltimoMensajeId();
        if (ultimoMensajeId != null
                && (participante.getUltimoMensajeLeidoId() == null
                    || ultimoMensajeId > participante.getUltimoMensajeLeidoId())) {
            mensajeRepo.marcarLeidos(conversacion.getId(), participante.getUsuario().getId(),
                    ultimoMensajeId, EstadoEntrega.LEIDO);
            participante.setUltimoMensajeLeidoId(ultimoMensajeId);
            acceso.guardar(participante);
        }
    }

    /**
     * Inserta el mensaje, actualiza el puntero de último mensaje y avisa a la otra parte.
     * El proveedor de destinatarios se pasa diferido para que la notificación sea secundaria:
     * si falla, la operación de envío ya persistida no se revierte.
     *
     * @param conversacion conversación destino
     * @param participante participación del autor
     * @param contenido contenido ya normalizado y validado
     * @param dto datos del cliente, incluido el UUID de idempotencia
     * @return mensaje persistido mapeado a DTO
     */
    private MensajeResponseDTO persistir(Conversacion conversacion,
                                         ConversacionParticipante participante,
                                         String contenido,
                                         MensajeCrearDTO dto) {
        Mensaje mensaje = new Mensaje();
        mensaje.setConversacion(conversacion);
        mensaje.setAutor(participante.getUsuario());
        mensaje.setContenido(contenido);
        mensaje.setEstadoEntrega(EstadoEntrega.ENVIADO);
        mensaje.setClienteMensajeId(dto.getClienteMensajeId());
        mensajeRepo.save(mensaje);

        conversacion.setUltimoMensajeId(mensaje.getId());
        conversacionRepo.save(conversacion);

        // Solo se avisa a la otra parte; el contenido del mensaje no se expone en la notificación.
        // El proveedor se evalúa dentro del bloque seguro de NotificacionEventosService:
        // un fallo al resolver participantes no afecta al mensaje ya guardado.
        notificacionEventosService.mensajeNuevo(conversacion.getId(), () ->
                acceso.participantes(conversacion.getId()).stream()
                        .map(ConversacionParticipante::getUsuario)
                        .filter(usuario -> usuario != null && usuario.getId() != null)
                        .filter(usuario -> !usuario.getId().equals(mensaje.getAutor().getId()))
                        .toList());

        return mapper.aMensaje(mensaje);
    }
}
