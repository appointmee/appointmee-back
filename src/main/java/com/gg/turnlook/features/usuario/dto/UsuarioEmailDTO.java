package com.gg.turnlook.features.usuario.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;






/** Criterio de búsqueda de un usuario por su correo. */
@Data
public class UsuarioEmailDTO {


    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El formato del email es invalido")
    private String email;


}


