package com.gg.turnlook.features.turno.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Empleado que aparece como columna en la agenda diaria de la sucursal. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoAgendaDTO {
    private Integer id;
    private String nombre;
    private String apellido;
    /** URL resuelta de la foto de perfil; null si el empleado no tiene imagen. */
    private String urlFotoPerfil;
}
