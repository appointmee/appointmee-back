package com.gg.turnlook.features.chat.dto;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Detalle de una conversación: datos del turno y participantes habilitados. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ConversacionDetalleDTO {

    private Integer id;
    private Integer sucursalId;
    private String sucursalNombre;
    private String sucursalFotoPerfil;
    private Integer turnoId;
    /** Nombre del servicio del turno asociado, si lo hay. */
    private String servicioNombre;
    /** Cliente que solicitó el turno (participante del chat). */
    private String clienteNombre;
    /** Empleado asignado al turno; es quien atiende y participa del chat. */
    private String profesionalNombre;
    private LocalDateTime fechaCreacion;
    /** Usuarios autorizados a leer y escribir, con el rol derivado del turno. */
    private List<ParticipanteResponseDTO> participantes;
}
