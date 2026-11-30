package com.gg.turnlook.features.usuario.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


/** Identificación mínima de un usuario, sin datos de contacto. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioMiniDTO {

    private String nombre;
    private String apellido;

}
