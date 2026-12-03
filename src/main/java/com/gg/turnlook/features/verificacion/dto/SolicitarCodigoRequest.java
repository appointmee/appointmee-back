package com.gg.turnlook.features.verificacion.dto;

import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

/**
 * @param canal medio por el que se enviará el código
 * @param destinatario email o teléfono en formato internacional
 */
@Builder
public record SolicitarCodigoRequest(

        @NotNull CanalVerificacion canal,
        @NotBlank String destinatario
        ) {

}
