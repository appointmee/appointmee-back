package com.gg.turnlook.features.servicio.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Data;
import org.hibernate.validator.constraints.URL;



/**
 * Cuerpo del alta de un servicio. La duración múltiplo de 30 se comprueba
 * además en el servicio, no solo aquí.
 */
@Data
public class ServicioCrearDTO {

    /** Nombre público de 4 a 60 caracteres, con letras, espacios, guiones y comas. */
    @NotBlank(message = "El nombre es obligatorio")
    @Size(min = 4, max = 60, message = "El nombre debe estar entre 4 y 60 caracteres")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s,-]+$",
             message = "El nombre solo puede tener letras y espacios")
    private String nombre;

    /** Descripción de 10 a 500 caracteres. */
    @NotBlank(message = "La descripcion es obligatoria")
    @Size(min = 10, max = 500, message = "La descripcion debe estar entre 10 y 500 caracteres")
    private String descripcion;

    /** Duración en minutos, entre 30 y 360; múltiplo de 30. */
    @NotNull(message = "La duracion es obligatoria")
    @Min(value = 30, message = "La duracion minima es de 30 minutos")
    @Max(value = 360, message = "La duracion maxima es de 360 minutos (6 horas)")
    private Integer duracion;

    /** Precio con hasta 6 enteros y 2 decimales. */
    @NotNull(message = "El precio es obligatorio")
    @DecimalMin(value = "0.01", message = "El precio minimo es 0.01")
    @DecimalMax(value = "999999.99", message = "El precio maximo es 999999.99")
    @Digits(integer = 6, fraction = 2,
            message = "El precio debe tener a lo sumo 6 enteros y 2 decimales")
    private BigDecimal precio;

    /** Sucursal que prestará el servicio; debe pertenecer al empleador. */
    @NotNull(message = "El ID de sucursal es obligatorio")
    @Positive(message = "El ID de sucursal debe ser positivo")
    private Integer sucursalId;


    /** URL de la imagen a subir al proveedor. */
    @NotBlank(message = "La foto de perfil es obligatoria")
    @URL(message = "La foto de perfil debe ser una URL valida")
    private String fotoUrl;

    /** Identificador público de la imagen en Cloudinary, usado para reemplazarla o borrarla. */
    private String fotoPublicId;

}
