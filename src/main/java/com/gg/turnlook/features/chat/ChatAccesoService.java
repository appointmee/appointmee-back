package com.gg.turnlook.features.chat;

import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Punto único de acceso a conversaciones y participantes.
 * Centraliza las validaciones de pertenencia para que los demás servicios
 * del chat no necesiten conocer los repositorios de participantes.
 */
@AllArgsConstructor
@Service
public class ChatAccesoService {

    private final ConversacionRepository conversacionRepo;
    private final ConversacionParticipanteRepository participanteRepo;

    /**
     * Resuelve la conversación o falla con 404 si el id no existe.
     *
     * @param conversacionId conversación consultada
     * @return la conversación persistida
     * @throws NotFoundException si no hay conversación con ese id
     */
    public Conversacion buscarConversacion(Integer conversacionId) {
        return conversacionRepo.findById(conversacionId)
                .orElseThrow(() -> new NotFoundException("No se encontró la conversación"));
    }

    /**
     * Verifica que el usuario sea participante de la conversación. Es la barrera común
     * de acceso para leer, enviar y marcar mensajes; un no participante recibe 403 para
     * no revelar la existencia del hilo.
     *
     * @param conversacionId conversación consultada
     * @param emailDelParticipante email del principal autenticado
     * @return la participación del usuario
     * @throws ForbiddenException si el usuario no pertenece a la conversación
     */
    public ConversacionParticipante participante(Integer conversacionId, String emailDelParticipante) {
        return participanteRepo.findByConversacionIdAndUsuarioEmail(conversacionId, emailDelParticipante)
                .orElseThrow(() -> new ForbiddenException(
                        "No tenés permisos para acceder a esta conversación"));
    }

    /**
     * Devuelve todos los participantes de una conversación, base para derivar roles y
     * destinatarios de notificaciones.
     *
     * @param conversacionId conversación consultada
     * @return participaciones registradas
     */
    public List<ConversacionParticipante> participantes(Integer conversacionId) {
        return participanteRepo.findByConversacionId(conversacionId);
    }

    /**
     * Resuelve las participaciones de varias conversaciones en una sola consulta y las
     * indexa por id de conversación, evitando N+1 consultas en el listado de resúmenes.
     *
     * @param conversacionIds ids de las conversaciones a resolver; vacío devuelve un mapa inmutable
     * @return participaciones agrupadas por conversación
     */
    public Map<Integer, List<ConversacionParticipante>> participantesPorConversacion(
            List<Integer> conversacionIds) {
        if (conversacionIds == null || conversacionIds.isEmpty()) {
            return Map.of();
        }
        return participanteRepo.findByConversacionIdIn(conversacionIds).stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        p -> p.getConversacion().getId()));
    }

    /**
     * Conversaciones en las que participa el usuario, ordenadas por id descendente.
     *
     * @param emailDelParticipante email del principal autenticado
     * @return participaciones del usuario
     */
    public List<ConversacionParticipante> participacionesDe(String emailDelParticipante) {
        return participanteRepo.findByUsuarioEmailOrderByConversacionIdDesc(emailDelParticipante);
    }

    /**
     * Comprobación booleana de pertenencia para el interceptor WebSocket.
     * No lanza excepción: el interceptor traduce el resultado a AccessDeniedException
     * antes de aceptar el SUBSCRIBE o el SEND.
     *
     * @param conversacionId conversación destino del frame STOMP
     * @param email email autenticado en el frame CONNECT
     * @return {@code true} si el usuario es participante
     */
    public boolean esParticipante(Integer conversacionId, String email) {
        return participanteRepo.findByConversacionIdAndUsuarioEmail(conversacionId, email).isPresent();
    }

    /**
     * Alta de las dos participaciones de una conversación nueva: el cliente que solicitó
     * el turno y el empleado que lo atiende (que puede ser el empleador de la sucursal).
     *
     * @param conversacion conversación recién persistida
     * @param cliente usuario solicitante
     * @param profesional usuario que atiende el turno
     */
    public void crearParticipantes(Conversacion conversacion, Usuario cliente, Usuario profesional) {
        crearParticipante(conversacion, cliente);
        crearParticipante(conversacion, profesional);
    }

    /**
     * Persiste cambios en la participación, usado para avanzar la marca de lectura.
     *
     * @param participante participación a guardar
     */
    public void guardar(ConversacionParticipante participante) {
        participanteRepo.save(participante);
    }

    /**
     * Indica si una conversación admite interacciones. Sin turno asociado no hay vencimiento;
     * con turno, se evalúa la ventana de tres días posteriores a su finalización.
     *
     * @param conversacion conversación consultada
     * @return {@code true} si la ventana sigue abierta
     */
    public boolean ventanaAbierta(Conversacion conversacion) {
        return conversacion.getTurno() == null || ventanaAbierta(conversacion.getTurno());
    }

    /**
     * El chat solo está disponible mientras el turno está activo y hasta 3 días
     * después de finalizado. Se toma {@code fechaModificacionEstado} como fin del turno
     * y, si no existe, se cae a {@code fechaHora}. Cancelados y pagos rechazados cierran
     * la ventana de inmediato; el límite de tres días es inclusivo.
     *
     * @param turno turno a evaluar; nulo equivale a ventana abierta
     * @return {@code true} si se puede interactuar
     */
    public boolean ventanaAbierta(Turno turno) {
        if (turno == null) return true;

        EstadoTurno estado = turno.getEstado();
        if (estado == EstadoTurno.CANCELADO || estado == EstadoTurno.PAGO_RECHAZADO) return false;
        if (estado != EstadoTurno.REALIZADO) return true;

        LocalDateTime fin = turno.getFechaModificacionEstado() != null
                ? turno.getFechaModificacionEstado()
                : turno.getFechaHora();
        return fin != null && !LocalDateTime.now().isAfter(fin.plusDays(3));
    }

    /**
     * Aplica la ventana de la conversación antes de permitir una operación del chat.
     *
     * @param conversacion conversación a validar
     * @throws ForbiddenException si la ventana está cerrada
     */
    public void validarVentana(Conversacion conversacion) {
        validarVentana(conversacion.getTurno());
    }

    /**
     * Aplica la ventana del turno antes de crear o usar su conversación.
     *
     * @param turno turno a validar
     * @throws ForbiddenException si el turno está cancelado, rechazado o finalizado hace más de 3 días
     */
    public void validarVentana(Turno turno) {
        if (!ventanaAbierta(turno)) {
            throw new ForbiddenException(
                    "Esta conversación ya no está disponible. Solo podés chatear durante el turno y hasta 3 días después.");
        }
    }

    /** Crea y persiste la participación de un usuario, con fecha de alta automática. */
    private void crearParticipante(Conversacion conversacion, Usuario usuario) {
        ConversacionParticipante participante = new ConversacionParticipante();
        participante.setConversacion(conversacion);
        participante.setUsuario(usuario);
        participanteRepo.save(participante);
    }
}
