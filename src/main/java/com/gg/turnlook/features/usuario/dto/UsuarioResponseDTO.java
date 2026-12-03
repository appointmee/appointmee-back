package com.gg.turnlook.features.usuario.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/** Datos públicos de un usuario: identificación y foto resuelta con placeholder. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioResponseDTO {


    private Integer id;
    private String nombre;
    private String apellido;
    private String email;
    private String urlFotoPerfil;

}


