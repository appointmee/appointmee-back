package com.gg.turnlook.features.servicio.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmpleadoAsignacionServicioDTO {

    private Integer id;
    private String nombre;
    private String apellido;
    private boolean asignado;
}
