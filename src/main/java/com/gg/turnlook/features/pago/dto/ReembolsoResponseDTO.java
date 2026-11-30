package com.gg.turnlook.features.pago.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Auditoría de un reembolso parcial o total, derivada de {@code PaymentRelease}.
 *
 * @param id                 identificador de la orden de reembolso
 * @param pagoId             pago al que pertenece
 * @param monto              importe devuelto al cliente
 * @param motivo             motivo declarado al solicitar el reembolso
 * @param providerReference  referencia devuelta por el proveedor de payouts
 * @param solicitadoEn       momento en que se registró la orden
 */
public record ReembolsoResponseDTO(
        Long id,
        Integer pagoId,
        BigDecimal monto,
        String motivo,
        String providerReference,
        LocalDateTime solicitadoEn) {
}
