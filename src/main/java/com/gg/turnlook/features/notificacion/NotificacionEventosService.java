package com.gg.turnlook.features.notificacion;

import com.gg.turnlook.features.solicitud.empleador.SolicitudEmpleador;
import com.gg.turnlook.features.turno.Turno;
import com.gg.turnlook.features.usuario.Usuario;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Genera las notificaciones in-app derivadas de eventos de negocio.
 *
 * <p>Es el único lugar donde se definen los textos y los destinatarios de cada evento.
 * Los módulos que producen el evento sólo invocan el método correspondiente después de
 * completar su operación. Ningún fallo al notificar se propaga: la operación original
 * ya se persistió y no debe verse afectada.</p>
 */
@Service
@RequiredArgsConstructor
public class NotificacionEventosService {

    private static final Logger log = LoggerFactory.getLogger(NotificacionEventosService.class);

    private final NotificacionService notificacionService;

    /**
     * Cambio de estado de un turno (distinto de PENDIENTE): avisa a cliente, profesional
     * asignado y empleador de la sucursal.
     *
     * @param turno turno ya persistido con el nuevo estado
     * @param estadoAnterior estado previo; se usa para evitar duplicados/ruido
     */
    public void turnoCambioEstado(Turno turno, com.gg.turnlook.features.turno.EstadoTurno estadoAnterior) {
        ejecutar("cambio de estado de turno", () -> {
            if (turno == null || turno.getId() == null || turno.getEstado() == null) return;
            if (turno.getEstado() == estadoAnterior) return;
            if (turno.getEstado() == com.gg.turnlook.features.turno.EstadoTurno.PENDIENTE) return;

            Integer turnoId = turno.getId();
            Integer sucursalId = sucursalId(turno);
            String nombreServicio = nombreServicio(turno);
            Set<String> avisados = new HashSet<>();

            String tituloCliente;
            String mensajeCliente;
            String tituloStaff;
            String mensajeStaff;

            switch (turno.getEstado()) {
                case CONFIRMADO -> {
                    tituloCliente = "Turno confirmado";
                    mensajeCliente = "Tu turno" + nombreServicio + " fue confirmado.";
                    tituloStaff = "Turno confirmado";
                    mensajeStaff = "El turno" + nombreServicio + " fue confirmado.";
                }
                case CANCELADO -> {
                    tituloCliente = "Turno cancelado";
                    mensajeCliente = "Tu turno" + nombreServicio + " fue cancelado.";
                    tituloStaff = "Turno cancelado";
                    mensajeStaff = "El turno" + nombreServicio + " fue cancelado.";
                }
                case REALIZADO -> {
                    tituloCliente = "Turno realizado";
                    mensajeCliente = "Tu turno" + nombreServicio + " fue marcado como realizado.";
                    tituloStaff = "Turno realizado";
                    mensajeStaff = "El turno" + nombreServicio + " fue marcado como realizado.";
                }
                case PAGO_RECHAZADO -> {
                    tituloCliente = "Pago rechazado";
                    mensajeCliente = "El pago de tu turno" + nombreServicio + " fue rechazado.";
                    tituloStaff = "Pago rechazado";
                    mensajeStaff = "El pago del turno" + nombreServicio + " fue rechazado.";
                }
                default -> {
                    return;
                }
            }

            String claveEvento = "TURNO:" + turnoId + ":" + turno.getEstado().name();
            avisar(turno.getCliente(), TipoNotificacion.TURNOS, tituloCliente, mensajeCliente,
                    TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
            avisar(turno.getEmpleado(), TipoNotificacion.TURNOS, tituloStaff, mensajeStaff,
                    TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
            avisar(empleador(turno), TipoNotificacion.TURNOS, tituloStaff, mensajeStaff,
                    TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
        });
    }

    /**
     * La solicitud de empleador fue enviada correctamente por el usuario.
     */
    public void solicitudEnviada(SolicitudEmpleador solicitud) {
        ejecutar("solicitud enviada", () ->
                avisar(solicitud.getUsuario(), TipoNotificacion.SOLICITUDES,
                        "Solicitud enviada",
                        "Tu solicitud de sucursal fue enviada correctamente.",
                        TipoDestinoNotificacion.SOLICITUD, solicitud.getId(), null,
                        new HashSet<>(), "SOLICITUD:" + solicitud.getId() + ":ENVIADA"));
    }

    /**
     * Solicitud de empleador resuelta: al usuario que la envió.
     *
     * @param solicitud solicitud aprobada o rechazada
     * @param aprobada {@code true} si la solicitud fue aceptada
     */
    public void solicitudResuelta(SolicitudEmpleador solicitud, boolean aprobada) {
        ejecutar("solicitud resuelta", () -> {
            String estado = aprobada ? "APROBADA" : "RECHAZADA";
            avisar(solicitud.getUsuario(), TipoNotificacion.SOLICITUDES,
                    aprobada ? "Solicitud aprobada" : "Solicitud rechazada",
                    aprobada
                            ? "Tu solicitud de sucursal fue aprobada."
                            : "Tu solicitud de sucursal fue rechazada.",
                    TipoDestinoNotificacion.SOLICITUD, solicitud.getId(), null,
                    new HashSet<>(), "SOLICITUD:" + solicitud.getId() + ":" + estado);
        });
    }

    /**
     * Reseña publicada: al profesional que atendió el turno y al empleador de la sucursal.
     * No notifica al cliente autor ni a terceros.
     *
     * @param turno turno reseñado
     */
    public void reseniaPublicada(Turno turno) {
        ejecutar("rese?a publicada", () -> {
            Integer turnoId = turno.getId();
            Integer sucursalId = sucursalId(turno);
            String nombreServicio = nombreServicio(turno);
            Set<String> avisados = new HashSet<>();
            String claveEvento = "TURNO:" + turnoId + ":RESENA";

            avisar(turno.getEmpleado(), TipoNotificacion.RESENAS,
                    "Nueva rese?a recibida",
                    "Recibiste una rese?a por el turno" + nombreServicio + ".",
                    TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
            avisar(empleador(turno), TipoNotificacion.RESENAS,
                    "Nueva rese?a en tu sucursal",
                    "Se public? una rese?a sobre un turno" + nombreServicio + " de tu sucursal.",
                    TipoDestinoNotificacion.TURNO, turnoId, sucursalId, avisados, claveEvento);
        });
    }

    private void avisar(Usuario destinatario, TipoNotificacion tipo, String titulo,
                        String mensaje, TipoDestinoNotificacion destinoTipo, Integer destinoId,
                        Integer sucursalId, Set<String> avisados, String claveEvento) {
        if (destinatario == null || destinatario.getEmail() == null) {
            return;
        }
        String email = destinatario.getEmail().trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty() || !avisados.add(email)) {
            return;
        }
        try {
            notificacionService.registrarSiNoExiste(email, tipo, titulo, mensaje,
                    destinoTipo, destinoId, sucursalId, claveEvento);
        } catch (Exception ex) {
            log.warn("No se pudo generar la notificaci?n '{}' para destino {}. La operaci?n original contin?a. Causa: {} - {}",
                    titulo, destinoTipo, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }



    private void ejecutar(String evento, Runnable accion) {
        try {
            accion.run();
        } catch (Exception ex) {
            log.warn("No se pudo generar la notificaci?n del evento '{}'. La operaci?n original contin?a. Causa: {} - {}",
                    evento, ex.getClass().getSimpleName(), ex.getMessage());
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
