package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleador;
import com.gg.turnlook.features.solicitud.empleado.SolicitudEmpleado;
import com.gg.turnlook.features.turno.EstadoTurno;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Genera las notificaciones in-app derivadas de eventos de negocio.
 *
 * Define textos y destinatarios. Los productores invocan estos métodos dentro
 * de la transacción que registra el cambio de negocio.
 */
@Service
@RequiredArgsConstructor
public class NotificacionEventosService {

    private final NotificacionService notificacionService;

    /**
     * Cambio de estado de un turno (distinto de PENDIENTE): avisa a cliente, profesional
     * asignado y empleador de la sucursal.
     *
     * @param turno turno ya persistido con el nuevo estado
     * @param estadoAnterior estado previo; se usa para evitar duplicados/ruido
     */
    public void turnoCambioEstado(Turno turno, EstadoTurno estadoAnterior) {
        if (turno != null) {
            turnoCambioEstado(turno, estadoAnterior, turno.getEstado());
        }
    }

    /**
     * Las actualizaciones masivas de JPA no sincronizan las entidades ya cargadas.
     * El productor pasa el estado escrito por el UPDATE después de comprobar que afectó una fila.
     */
    public void turnoCambioEstado(Turno turno, EstadoTurno estadoAnterior, EstadoTurno nuevoEstado) {
        if (turno == null || turno.getId() == null || nuevoEstado == null
                || nuevoEstado == estadoAnterior || nuevoEstado == EstadoTurno.PENDIENTE) {
            return;
        }

        Integer turnoId = turno.getId();
        Integer sucursalId = sucursalId(turno);
        String nombreServicio = nombreServicio(turno);
        String titulo;
        String mensajeCliente;
        String mensajeStaff;
        switch (nuevoEstado) {
            case CONFIRMADO -> {
                titulo = "Turno confirmado";
                mensajeCliente = "Tu turno" + nombreServicio + " fue confirmado.";
                mensajeStaff = "El turno" + nombreServicio + " fue confirmado.";
            }
            case CANCELADO -> {
                titulo = "Turno cancelado";
                mensajeCliente = "Tu turno" + nombreServicio + " fue cancelado.";
                mensajeStaff = "El turno" + nombreServicio + " fue cancelado.";
            }
            case REALIZADO -> {
                titulo = "Turno realizado";
                mensajeCliente = "Tu turno" + nombreServicio + " fue marcado como realizado.";
                mensajeStaff = "El turno" + nombreServicio + " fue marcado como realizado.";
            }
            case PAGO_RECHAZADO -> {
                titulo = "Pago rechazado";
                mensajeCliente = "El pago de tu turno" + nombreServicio + " fue rechazado.";
                mensajeStaff = "El pago del turno" + nombreServicio + " fue rechazado.";
            }
            default -> {
                return;
            }
        }

        String claveEvento = "TURNO:" + turnoId + ":" + nuevoEstado.name();
        Set<Integer> avisados = new HashSet<>();
        avisar(turno.getCliente(), TipoNotificacion.TURNOS, titulo, mensajeCliente,
                TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
        avisar(turno.getEmpleado(), TipoNotificacion.TURNOS, titulo, mensajeStaff,
                TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
        avisar(empleador(turno), TipoNotificacion.TURNOS, titulo, mensajeStaff,
                TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
    }

    public void invitacionEnviada(SolicitudEmpleado solicitud) {
        Usuario invitado = solicitud.getEmpleado();
        Usuario empleador = solicitud.getSucursal().getEmpleador();
        String sucursal = textoNotificacion(solicitud.getSucursal().getNombre());
        avisarInvitacion(solicitud, empleador, "ENVIADA", "Invitación enviada",
                "Enviaste una invitación a " + nombreNotificacion(invitado) + " para trabajar en " + sucursal + ".");
        avisarInvitacion(solicitud, invitado, "RECIBIDA", "Nueva invitación de trabajo",
                nombreNotificacion(empleador) + " te invitó a trabajar en " + sucursal + ".");
    }

    public void invitacionResuelta(SolicitudEmpleado solicitud, boolean aceptada) {
        String respuesta = aceptada ? "aceptó" : "rechazó";
        avisarInvitacion(solicitud, solicitud.getSucursal().getEmpleador(), solicitud.getEstado().name(),
                aceptada ? "Invitación aceptada" : "Invitación rechazada",
                nombreNotificacion(solicitud.getEmpleado()) + " " + respuesta
                        + " la invitación para trabajar en " + textoNotificacion(solicitud.getSucursal().getNombre()) + ".");
    }

    private void avisarInvitacion(SolicitudEmpleado solicitud, Usuario destinatario, String evento,
                                  String titulo, String mensaje) {
        notificacionService.registrarSiNoExiste(destinatario, TipoNotificacion.SOLICITUDES,
                titulo, mensaje, TipoDestinoNotificacion.SOLICITUD_EMPLEADO, solicitud.getId(),
                solicitud.getSucursal().getId(), "SOLICITUD_EMPLEADO:" + solicitud.getId() + ":" + evento);
    }

    private String nombreNotificacion(Usuario usuario) {
        return textoNotificacion((usuario.getNombre() + " " + usuario.getApellido()).strip());
    }

    private String textoNotificacion(String texto) {
        if (texto.codePointCount(0, texto.length()) <= 100) return texto;
        return texto.substring(0, texto.offsetByCodePoints(0, 100)) + "…";
    }

    /** La solicitud de empleador fue enviada correctamente por el usuario. */
    public void solicitudEnviada(SolicitudEmpleador solicitud) {
        notificacionService.registrarSiNoExiste(solicitud.getUsuario(), TipoNotificacion.SOLICITUDES,
                "Solicitud enviada", "Tu solicitud de sucursal fue enviada correctamente.",
                TipoDestinoNotificacion.SOLICITUD, solicitud.getId(), null,
                "SOLICITUD:" + solicitud.getId() + ":ENVIADA");
    }

    public void solicitudRecibida(SolicitudEmpleador solicitud, Usuario administrador) {
        notificacionService.registrarSiNoExiste(administrador, TipoNotificacion.SOLICITUDES,
                "Nueva solicitud de sucursal",
                nombreNotificacion(solicitud.getUsuario()) + " envió una solicitud pendiente de revisión.",
                TipoDestinoNotificacion.SOLICITUD, solicitud.getId(), null,
                "SOLICITUD:" + solicitud.getId() + ":RECIBIDA");
    }

    /**
     * Solicitud de empleador resuelta: al usuario que la envió.
     *
     * @param solicitud solicitud aprobada o rechazada
     * @param aprobada {@code true} si la solicitud fue aceptada
     */
    public void solicitudResuelta(SolicitudEmpleador solicitud, boolean aprobada) {
        String estado = aprobada ? "APROBADA" : "RECHAZADA";
        notificacionService.registrarSiNoExiste(solicitud.getUsuario(), TipoNotificacion.SOLICITUDES,
                aprobada ? "Solicitud aprobada" : "Solicitud rechazada",
                aprobada ? "Tu solicitud de sucursal fue aprobada." : "Tu solicitud de sucursal fue rechazada.",
                TipoDestinoNotificacion.SOLICITUD, solicitud.getId(), null,
                "SOLICITUD:" + solicitud.getId() + ":" + estado);
    }

    /**
     * Reseña publicada: al profesional que atendió el turno y al empleador de la sucursal.
     * No notifica al cliente autor ni a terceros.
     *
     * @param turno turno reseñado
     */
    public void reseniaPublicada(Turno turno) {
        Integer turnoId = turno.getId();
        Integer sucursalId = sucursalId(turno);
        String nombreServicio = nombreServicio(turno);
        Set<Integer> avisados = new HashSet<>();
        if (turno.getCliente() != null) {
            avisados.add(turno.getCliente().getId());
        }
        String claveEvento = "TURNO:" + turnoId + ":RESENA";

        avisar(turno.getEmpleado(), TipoNotificacion.RESENAS,
                "Nueva reseña recibida",
                "Recibiste una reseña por el turno" + nombreServicio + ".",
                TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
        avisar(empleador(turno), TipoNotificacion.RESENAS,
                "Nueva reseña en tu sucursal",
                "Se publicó una reseña sobre un turno" + nombreServicio + " de tu sucursal.",
                TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
    }

    private void avisar(Usuario destinatario, TipoNotificacion tipo, String titulo,
                        String mensaje, TipoDestinoNotificacion destinoTipo, Integer destinoId,
                        Integer sucursalId, Set<Integer> avisados, String claveEvento) {
        if (destinatario != null && avisados.add(destinatario.getId())) {
            notificacionService.registrarSiNoExiste(destinatario, tipo, titulo, mensaje,
                    destinoTipo, destinoId, sucursalId, claveEvento);
        }
    }

    private Integer sucursalId(Turno turno) {
        if (turno == null || turno.getServicio() == null
                || turno.getServicio().getSucursal() == null) {
            return null;
        }
        return turno.getServicio().getSucursal().getId();
    }

    private String nombreServicio(Turno turno) {
        if (turno == null || turno.getServicio() == null || turno.getServicio().getNombre() == null
                || turno.getServicio().getNombre().isBlank()) {
            return "";
        }
        return " de " + turno.getServicio().getNombre().trim();
    }

    private Usuario empleador(Turno turno) {
        if (turno == null || turno.getServicio() == null
                || turno.getServicio().getSucursal() == null) {
            return null;
        }
        return turno.getServicio().getSucursal().getEmpleador();
    }
}
