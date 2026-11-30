package com.gg.turnlook.features.usuario.dto;

import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;










/** Datos mínimos de la sesión actual, usados al iniciar y al verificar el email. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioMeDTO {


    private Integer id;
    /** Nombres de los roles en formato ERol, sin las entidades Rol. */
    private Set<String> roles;
    /** URL de la foto o la imagen predeterminada si no tiene. */
    private String fotoPerfil;


}



