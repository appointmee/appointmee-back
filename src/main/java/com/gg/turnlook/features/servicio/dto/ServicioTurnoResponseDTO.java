package com.gg.turnlook.features.servicio.dto;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;




/**
 * Datos mínimos del servicio incluidos en la respuesta de un turno.
 * Evita exponer el servicio completo en las consultas de reservas.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ServicioTurnoResponseDTO {

    /** Identificador del servicio. */
    private Integer id;
    /** Nombre del servicio. */
    private String nombre;
    /** Precio vigente del servicio asociado al turno. */
    private BigDecimal precio;
    /** Duración en minutos, usada para calcular el horario del turno. */
    private Integer duracion;
}
