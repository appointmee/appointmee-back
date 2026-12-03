package com.gg.turnlook.features.notificacion.dto;

import com.gg.turnlook.features.notificacion.TipoDestinoNotificacion;
import com.gg.turnlook.features.notificacion.TipoNotificacion;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Representación pública de una notificación: nunca expone al usuario dueño. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionDTO {

    private Integer id;
    private TipoNotificacion tipo;
    private String titulo;
    private String mensaje;
    /** Fecha de creación de la notificación, no la del evento de negocio. */
    private LocalDateTime fecha;
    /** Indica si el usuario ya la marcó como leída. */
    private boolean leida;
    /** Destino concreto (turno, pago, solicitud o conversación); puede faltar. */
    private TipoDestinoNotificacion destinoTipo;
    /** Id de la entidad indicada por {@code destinoTipo}; nulo si no hay destino. */
    private Integer destinoId;
    /** Sucursal asociada al destino, necesaria para construir rutas de turnos y pagos. */
    private Integer sucursalId;
}
