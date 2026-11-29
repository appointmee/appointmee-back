package com.gg.turnlook.features.turno.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoAgendaDTO {
    private Integer id;
    private String nombre;
    private String apellido;
    private String urlFotoPerfil;
}
