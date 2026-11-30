package com.gg.turnlook.features.solicitud.empleador.dto;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.usuario.dto.UsuarioResponseDTO;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;




/**
 * Detalle de una solicitud de empleador para administración o para su autor.
 * Incluye al solicitante y las ubicaciones propuestas, no solo los datos del resumen.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudEmpleadorResponseDTO {


    /** Identificador de la solicitud. */
    private Integer id;
    /** Justificación enviada por el solicitante. */
    private String motivo;
    /** Estado actual: PENDIENTE, APROBADA o RECHAZADA. */
    private EstadoSolicitud estado;
    /** Fecha de envío, fijada al persistir. */
    private LocalDate fechaSolicitud;
    /** Solicitante con su foto resuelta; ausente si la solicitud no tiene usuario. */
    private UsuarioResponseDTO usuario;

    /** Ubicaciones propuestas; vacío en solicitudes históricas que no registraron ninguna. */
    private List<UbicacionSolicitudResponseDTO> ubicaciones;


}




