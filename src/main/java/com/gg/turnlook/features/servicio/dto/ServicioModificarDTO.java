package com.gg.turnlook.features.servicio.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Data;
import org.hibernate.validator.constraints.URL;







/**
 * Modificación parcial de un servicio: los campos {@code null} no se tocan y
 * la foto solo se cambia si la URL llega con contenido.
 */
@Data
public class ServicioModificarDTO {


    /** Nombre de 4 a 60 caracteres; {@code null} conserva el actual. */
    @Size(min = 4, max = 60, message = "El nombre debe estar entre 4 y 60 caracteres")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s,-]+$",
            message = "El nombre solo puede tener letras y espacios")
    private String nombre;


    /** Descripción de 10 a 500 caracteres; {@code null} conserva la actual. */
    @Size(min = 10, max = 500, message = "La descripcion debe estar entre 10 y 500 caracteres")
    private String descripcion;


    /** Duración en minutos; el servicio exige además que sea múltiplo de 30. */
    @Min(value = 30, message = "La duracion minima es de 30 minutos")
    @Max(value = 360, message = "La duracion maxima es de 360 minutos (6 horas)")
    private Integer duracion;


    /** Precio con hasta 6 enteros y 2 decimales; {@code null} conserva el actual. */
    @DecimalMin(value = "0.01", message = "El precio minimo es 0.01")
    @DecimalMax(value = "999999.99", message = "El precio maximo es 999999.99")
    @Digits(integer = 6, fraction = 2,
            message = "El precio debe tener a lo sumo 6 enteros y 2 decimales")
    private BigDecimal precio;


    /** Nueva URL de la imagen; vacía o {@code null} conserva la actual. */
    @URL(message = "La foto de perfil debe ser una URL valida")
    private String fotoUrl;

    /** Identificador público de la nueva imagen en Cloudinary. */
    private String fotoPublicId;

}
