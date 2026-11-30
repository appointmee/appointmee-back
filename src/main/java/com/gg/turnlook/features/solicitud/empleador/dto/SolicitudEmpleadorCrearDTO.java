package com.gg.turnlook.features.solicitud.empleador.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;




/**
 * Cuerpo del alta de solicitud de empleador.
 * Las restricciones responden 400 antes de llegar al servicio, que las replica
 * para no depender solo de la validación web.
 */
@Data
public class SolicitudEmpleadorCrearDTO {


    /** Justificación de 20 a 3000 caracteres; el servicio la recorta antes de guardar. */
    @NotBlank(message = "El motivo es obligatorio")
    @Size(min = 20, max = 3000,
            message = "El motivo debe tener entre 20 y 3000 caracteres")
    private String motivo;

    /**
     * Ubicaciones elegidas en Places: entre 1 y 10. El límite se valida aquí y
     * en el servicio para no depender exclusivamente de la capa web.
     */
    @Valid
    @NotEmpty(message = "Debe incluir al menos una ubicacion")
    @Size(max = 10, message = "Una solicitud puede incluir como maximo 10 ubicaciones")
    private List<@Valid UbicacionSolicitudDTO> ubicaciones = new ArrayList<>();


}



