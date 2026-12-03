package com.gg.turnlook.features.usuario.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;


/**
 * Actualización parcial de un usuario (PATCH). Los campos nulos se ignoran.
 * Email y contraseña no se cambian aquí: el primero exige confirmación desde el
 * correo nuevo y el segundo usa el flujo de cambio de contraseña.
 */
@Data
public class UsuarioModificarDTO {


    @Size(min = 3, max = 60, message = "El nombre debe estar entre 3 y 60 caracteres")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ ]+$", message = "El nombre solo puede contener letras")
    private String nombre;

    @Size(min = 3, max = 60, message = "El apellido debe estar entre 3 y 60 caracteres")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ ]+$", message = "El apellido solo puede contener letras")
    private String apellido;

    /** Si llega con valor, la operación se rechaza para forzar el endpoint dedicado. */
    @Size(min = 8, max = 67, message = "La contraseña debe tener como minimo 8 caracteres")
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%&*!_-]).+$",
            message = "La contraseña debe contener al menos una minuscula, una mayuscula, " +
                    "un numero y un caracter especial (@#$%&*!_-)")
    private String password;

    /** Si difiere del correo actual, solo se toma como solicitud de cambio pendiente. */
    @Email(message = "El formato del email es invalido")
    @Size(min = 8, max = 150, message = "El email debe estar entre 8 y 150 caracteres")
    private String email;

    /** URL de Cloudinary de la nueva foto; vacía no reemplaza la anterior. */
    @URL(message = "La foto de perfil debe ser una URL valida")
    private String fotoUrl;

    /** Identificador del recurso en Cloudinary correspondiente a fotoUrl. */
    private String fotoPublicId;
}
