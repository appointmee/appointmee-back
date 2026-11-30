package com.gg.turnlook.features.chat.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Participante habilitado del chat, con el rol calculado a partir del turno. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ParticipanteResponseDTO {

    private Integer usuarioId;
    private String nombre;
    private String apellido;
    /** {@code CLIENTE} para el solicitante del turno, {@code EMPLEADO} para el atendedor. */
    private String rol;
}
