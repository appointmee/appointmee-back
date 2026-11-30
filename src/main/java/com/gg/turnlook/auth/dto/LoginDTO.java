package com.gg.turnlook.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Credenciales enviadas por el cliente para iniciar sesión.
 * La contraseña viaja en texto plano dentro del cuerpo cifrado de la petición y se valida con BCrypt en el servicio.
 */
@Data
public class LoginDTO {

    /** Email de la cuenta; se valida formato y presencia. */
    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El formato del email es invalido")
    private String email;

    /** Contraseña tal como la ingresa el usuario; nunca se persiste en este DTO. */
    @NotBlank(message = "La contraseña es obligatoria")
    private String pass;

    /**
     * Crea credenciales para el login.
     *
     * @param email email de la cuenta
     * @param pass contraseña en texto plano
     */
    public LoginDTO(String email, String pass) {
        this.email = email;
        this.pass = pass;
    }

    public LoginDTO() {
    }


}
