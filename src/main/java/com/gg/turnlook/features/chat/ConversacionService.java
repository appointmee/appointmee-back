package com.gg.turnlook.features.chat;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.ConflictException;
import com.gg.turnlook.common.exception.ForbiddenException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.chat.dto.AccesoChatTurnoDTO;
import com.gg.turnlook.features.chat.dto.ConversacionCrearDTO;
import com.gg.turnlook.features.chat.dto.ConversacionDetalleDTO;
import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.turno.TurnoRepository;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Alta, listado y detalle de conversaciones. */
@AllArgsConstructor
@Service
public class ConversacionService {

    private final ConversacionRepository conversacionRepo;
    private final MensajeRepository mensajeRepo;
    private final UsuarioService usuarioService;
    private final TurnoRepository turnoRepo;
    private final ChatAccesoService acceso;
    private final ChatMapper mapper;

    /**
     * Crea la conversación de forma idempotente a partir de un turno.
     * Participan quien lo solicita ({@code turno.cliente}) y quien lo desarrolla
     * ({@code turno.empleado}), que puede ser el empleador de la sucursal.
     * Solo una de esas dos partes puede crearla y la ventana del turno debe estar abierta.
     *
     * @param dto identificador del turno
     * @param email email del principal autenticado
     * @return detalle de la conversación creada o de la ya existente para el turno
     */
    @Transactional
    public ConversacionDetalleDTO crear(ConversacionCrearDTO dto, String email) {
        if (dto.getTurnoId() == null) {
            throw new BadRequestException("Falta el identificador del turno");
        }

        Usuario actual = usuarioService.listarUsuarioPorEmail(email);
        Turno turno = turnoRepo.findById(dto.getTurnoId())
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));

        if (turno.getServicio() == null || turno.getServicio().getSucursal() == null) {
            throw new BadRequestException("El turno no tiene una sucursal asociada");
        }
        Sucursal sucursal = turno.getServicio().getSucursal();

        Usuario cliente = turno.getCliente();
        if (cliente == null) {
            throw new BadRequestException("El turno no tiene un cliente asociado");
        }
        Usuario atendedor = turno.getEmpleado();
        if (atendedor == null) {
            throw new ConflictException("El turno no tiene un empleado asignado que lo atienda");
        }
        if (atendedor.getId().equals(cliente.getId())) {
            throw new BadRequestException("El cliente y el empleado no pueden ser la misma persona");
        }

        acceso.validarVentana(turno);

        // Ser empleador de la sucursal no habilita por sí solo: debe ser quien atiende el turno.
        boolean esCliente = cliente.getId().equals(actual.getId());
        boolean esAtendedor = atendedor.getId().equals(actual.getId());
        if (!esCliente && !esAtendedor) {
            throw new ForbiddenException("No tenés permisos para crear esta conversación");
        }

        // Un turno tiene una sola conversación: reutilizarla hace idempotente el alta.
        Conversacion conversacion = conversacionRepo.findByTurnoId(turno.getId())
                .orElseGet(() -> crearConversacion(sucursal, turno, cliente, atendedor));

        return mapper.aDetalle(conversacion, acceso.participantes(conversacion.getId()));
    }

    /**
     * Arma el listado de conversaciones del usuario omitiendo las que ya salieron de la
     * ventana de interacción. Últimos mensajes, participantes y contadores se resuelven
     * en bloque; el resultado se ordena por fecha del último mensaje, con los chats sin
     * mensajes al final.
     *
     * @param email email del principal autenticado
     * @return resúmenes con interlocutor, rol y cantidad de no leídos
     */
    @Transactional(readOnly = true)
    public List<ConversacionResumenDTO> listar(String email) {
        Usuario actual = usuarioService.listarUsuarioPorEmail(email);
        List<ConversacionParticipante> participaciones = acceso.participacionesDe(email);

        // Últimos mensajes, participantes y no leídos se resuelven en bloque para
        // evitar una consulta por cada conversación del usuario.
        List<Integer> idsConversaciones = participaciones.stream()
                .map(p -> p.getConversacion().getId())
                .toList();

        Map<Long, Mensaje> ultimosMensajes = mensajeRepo.findAllById(
                participaciones.stream()
                        .map(p -> p.getConversacion().getUltimoMensajeId())
                        .filter(java.util.Objects::nonNull)
                        .toList())
                .stream()
                .collect(java.util.stream.Collectors.toMap(Mensaje::getId, m -> m, (a, b) -> a));

        Map<Integer, List<ConversacionParticipante>> participantesPorConversacion =
                acceso.participantesPorConversacion(idsConversaciones);

        Map<Integer, Long> noLeidosPorConversacion = mensajeRepo
                .contarNoLeidosPorConversacion(email).stream()
                .collect(java.util.stream.Collectors.toMap(
                        fila -> ((Number) fila[0]).intValue(),
                        fila -> ((Number) fila[1]).longValue(),
                        (a, b) -> a));

        List<ConversacionResumenDTO> resumenes = new ArrayList<>();
        for (ConversacionParticipante participante : participaciones) {
            Conversacion conversacion = participante.getConversacion();
            // Fuera de ventana se omite del listado; no se elimina el historial.
            if (!acceso.ventanaAbierta(conversacion)) continue;

            Mensaje ultimo = conversacion.getUltimoMensajeId() == null
                    ? null
                    : ultimosMensajes.get(conversacion.getUltimoMensajeId());

            long noLeidos = noLeidosPorConversacion.getOrDefault(conversacion.getId(), 0L);

            List<ConversacionParticipante> participantes =
                    participantesPorConversacion.getOrDefault(conversacion.getId(), List.of());
            String interlocutor = participantes.stream()
                    .filter(p -> !p.getUsuario().getId().equals(actual.getId()))
                    .map(p -> p.getUsuario().getNombre() + " " + p.getUsuario().getApellido())
                    .findFirst()
                    .orElse("Sin interlocutor");

            Turno turno = conversacion.getTurno();
            resumenes.add(new ConversacionResumenDTO(
                    conversacion.getId(),
                    conversacion.getSucursal().getId(),
                    conversacion.getSucursal().getNombre(),
                    turno != null ? turno.getId() : null,
                    turno != null && turno.getServicio() != null
                            ? turno.getServicio().getNombre() : null,
                    turno != null && turno.getCliente() != null
                            ? mapper.nombreCompleto(turno.getCliente()) : null,
                    turno != null && turno.getEmpleado() != null
                            ? mapper.nombreCompleto(turno.getEmpleado()) : null,
                    conversacion.getFechaCreacion(),
                    ultimo != null ? ultimo.getContenido() : null,
                    ultimo != null ? ultimo.getFechaCreacion() : null,
                    noLeidos,
                    interlocutor,
                    mapper.rolDe(conversacion, actual.getId())));
        }

        resumenes.sort(Comparator.comparing(
                ConversacionResumenDTO::getUltimoMensajeFecha,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return resumenes;
    }

    /**
     * Devuelve el detalle de una conversación propia y vigente, con los roles derivados
     * del turno en la respuesta.
     *
     * @param conversacionId conversación consultada
     * @param email email del principal autenticado
     * @return detalle con participantes y datos del turno
     */
    @Transactional(readOnly = true)
    public ConversacionDetalleDTO obtener(Integer conversacionId, String email) {
        Conversacion conversacion = conversacionRepo.findDetalleById(conversacionId)
                .orElseThrow(() -> new NotFoundException("No se encontró la conversación"));
        acceso.participante(conversacion.getId(), email);
        acceso.validarVentana(conversacion);
        return mapper.aDetalle(conversacion, acceso.participantes(conversacion.getId()));
    }

    /**
     * Resuelve el acceso al chat desde el detalle de un turno. Solo el cliente que lo
     * solicitó y el empleado que lo desarrolla pueden ver la opción, y únicamente con
     * la ventana abierta. Si el turno aún no tiene conversación, se habilita el acceso
     * y el alta se hace de forma idempotente al abrir el chat. Un tercero recibe una
     * respuesta sin id ni contador: no se filtra la existencia del hilo.
     *
     * @param turnoId turno consultado desde el detalle
     * @param email email del principal autenticado
     * @return acceso resuelto con conversación, interlocutor, rol y mensajes no leídos
     */
    @Transactional(readOnly = true)
    public AccesoChatTurnoDTO accesoDesdeTurno(Integer turnoId, String email) {
        if (turnoId == null) {
            throw new BadRequestException("Falta el identificador del turno");
        }
        Turno turno = turnoRepo.findById(turnoId)
                .orElseThrow(() -> new NotFoundException("No se encontró el turno"));

        Usuario cliente = turno.getCliente();
        Usuario atendedor = turno.getEmpleado();
        boolean esCliente = mismoEmail(cliente == null ? null : cliente.getEmail(), email);
        boolean esAtendedor = mismoEmail(atendedor == null ? null : atendedor.getEmail(), email);

        Usuario interlocutor = esCliente ? atendedor : cliente;
        String nombreInterlocutor = interlocutor == null ? null : mapper.nombreCompleto(interlocutor);
        String rol = esCliente ? "CLIENTE" : "EMPLEADO";

        // Demo 4: un usuario sin relación con el turno no ve la opción de chat,
        // y la ventana cerrada tampoco habilita el acceso.
        if ((!esCliente && !esAtendedor) || !acceso.ventanaAbierta(turno)) {
            return new AccesoChatTurnoDTO(null, false, false, 0L, null, null);
        }

        Conversacion conversacion = conversacionRepo.findByTurnoId(turnoId).orElse(null);
        if (conversacion == null || !acceso.esParticipante(conversacion.getId(), email)) {
            // Parte autorizada sin chat todavía: el alta se hace al abrirlo (POST idempotente).
            return new AccesoChatTurnoDTO(
                    null, true, false, 0L, nombreInterlocutor, rol);
        }

        long noLeidos = mensajeRepo.contarNoLeidosPorConversacion(email).stream()
                .filter(fila -> ((Number) fila[0]).intValue() == conversacion.getId())
                .mapToLong(fila -> ((Number) fila[1]).longValue())
                .findFirst()
                .orElse(0L);

        return new AccesoChatTurnoDTO(
                conversacion.getId(), true, true, noLeidos, nombreInterlocutor, rol);
    }

    /** Compara emails normalizando mayúsculas y espacios; nulo nunca coincide. */
    private boolean mismoEmail(String candidato, String email) {
        if (candidato == null || email == null) {
            return false;
        }
        return candidato.trim().toLowerCase(Locale.ROOT)
                .equals(email.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Persiste la conversación y, en el mismo proceso, habilita a cliente y atendedor
     * como participantes.
     *
     * @param sucursal sucursal del servicio del turno
     * @param turno turno origen de la conversación
     * @param cliente usuario solicitante
     * @param atendedor usuario que desarrolla el turno
     * @return la conversación persistida
     */
    private Conversacion crearConversacion(Sucursal sucursal, Turno turno,
                                           Usuario cliente, Usuario atendedor) {
        Conversacion conversacion = new Conversacion();
        conversacion.setSucursal(sucursal);
        conversacion.setTurno(turno);
        conversacion.setCliente(cliente);
        conversacionRepo.save(conversacion);

        acceso.crearParticipantes(conversacion, cliente, atendedor);
        return conversacion;
    }
}
