package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.chat.dto.ConversacionDetalleDTO;
import com.gg.turnlook.features.chat.dto.MensajeResponseDTO;
import com.gg.turnlook.features.chat.dto.ParticipanteResponseDTO;
import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeo de entidades a DTOs. El rol no se persiste: se deriva del turno.
 */
@Component
public class ChatMapper {

    /**
     * Compone el detalle de la conversación, resolviendo el rol de cada participante
     * a partir del turno y dejando en nulo los datos de turno si no los hay.
     *
     * @param conversacion conversación a mapear
     * @param participantes participantes habilitados de la conversación
     * @return detalle listo para la respuesta
     */
    public ConversacionDetalleDTO aDetalle(Conversacion conversacion,
                                           List<ConversacionParticipante> participantes) {
        List<ParticipanteResponseDTO> participantesDTO = participantes.stream()
                .map(p -> new ParticipanteResponseDTO(
                        p.getUsuario().getId(),
                        p.getUsuario().getNombre(),
                        p.getUsuario().getApellido(),
                        rolDe(conversacion, p.getUsuario().getId())))
                .toList();

        Turno turno = conversacion.getTurno();
        Imagen fotoSucursal = conversacion.getSucursal().getFotoPerfil();
        return new ConversacionDetalleDTO(
                conversacion.getId(),
                conversacion.getSucursal().getId(),
                conversacion.getSucursal().getNombre(),
                fotoSucursal != null ? fotoSucursal.getFotoValida() : null,
                turno != null ? turno.getId() : null,
                turno != null && turno.getServicio() != null
                        ? turno.getServicio().getNombre() : null,
                turno != null && turno.getCliente() != null
                        ? nombreCompleto(turno.getCliente()) : null,
                turno != null && turno.getEmpleado() != null
                        ? nombreCompleto(turno.getEmpleado()) : null,
                conversacion.getFechaCreacion(),
                participantesDTO);
    }

    /**
     * Compone el nombre visible de un usuario y recorta espacios sobrantes.
     *
     * @param usuario usuario a mostrar
     * @return nombre y apellido en una sola cadena
     */
    public String nombreCompleto(Usuario usuario) {
        return (usuario.getNombre() + " " + usuario.getApellido()).trim();
    }

    /**
     * Expone el mensaje con el autor, su estado de entrega y el UUID de idempotencia,
     * sin incluir datos de la conversación completa.
     *
     * @param mensaje mensaje persistido
     * @return representación pública del mensaje
     */
    public MensajeResponseDTO aMensaje(Mensaje mensaje) {
        Usuario autor = mensaje.getAutor();
        return new MensajeResponseDTO(
                mensaje.getId(),
                mensaje.getConversacion().getId(),
                autor.getId(),
                autor.getNombre() + " " + autor.getApellido(),
                mensaje.getContenido(),
                mensaje.getFechaCreacion(),
                mensaje.getEstadoEntrega(),
                mensaje.getClienteMensajeId());
    }

    /**
     * Deriva el rol del participante desde el turno, sin persistirlo.
     * Si la conversación no tiene turno, o el usuario no es quien lo solicitó,
     * se reporta EMPLEADO: es el valor por defecto para conversaciones independientes.
     *
     * @param conversacion conversación a la que pertenece el usuario
     * @param usuarioId id del participante
     * @return {@code CLIENTE} para el solicitante del turno, {@code EMPLEADO} para los demás
     */
    public String rolDe(Conversacion conversacion, Integer usuarioId) {
        Turno turno = conversacion.getTurno();
        boolean esSolicitante = turno != null && turno.getCliente() != null
                && turno.getCliente().getId().equals(usuarioId);
        return esSolicitante ? "CLIENTE" : "EMPLEADO";
    }
}
