package com.gg.turnlook.features.turno.dto;

import com.gg.turnlook.features.turno.EstadoTurno;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;







/** Resumen de un turno para listados, con la puntuación de su reseña si la tiene. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TurnoMiniDTO {


    private Integer id;
    private String nombreServicio;
    private LocalDateTime fechaTurno;
    private EstadoTurno estadoTurno;
    /** Puntuación de la reseña; null cuando el turno no fue reseñado. */
    private Integer puntuacion;

}


