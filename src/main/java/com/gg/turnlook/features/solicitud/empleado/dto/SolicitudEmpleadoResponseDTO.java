package com.gg.turnlook.features.solicitud.empleado.dto;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.sucursal.dto.SucursalMiniDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/**
 * Detalle de una invitación a empleado, visible solo para el invitado y el
 * empleador de la sucursal. La sucursal se devuelve con datos públicos y puntuación.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleadoResponseDTO {


    /** Identificador de la invitación. */
    private Integer id;
    /** Estado actual: PENDIENTE, APROBADA o RECHAZADA. */
    private EstadoSolicitud estadoSolicitud;
    /** Fecha de envío, fijada al persistir. */
    private LocalDate fechaSolicitud;
    /** Usuario invitado, con la foto resuelta. */
    private UsuarioResponseDTO empleado;
    /** Sucursal invitante, con categoría, días de apertura y puntuaciones. */
    private SucursalMiniDTO sucursal;
    private boolean esInvitado;


}




