package com.gg.turnlook.features.pago.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Solicitud de reembolso total o parcial. */
public record RefundRequestDTO(
        /** Importe a devolver; debe ser positivo y no superar el cobro original. */
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        /** Motivo del reembolso, registrado en el resultado de la operación. */
        @NotBlank @Size(max = 100) String reason) {
}
