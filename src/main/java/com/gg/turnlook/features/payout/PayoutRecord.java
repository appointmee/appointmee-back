package com.gg.turnlook.features.payout;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Representación del resultado persistido, sin depender de JPA. */
public record PayoutRecord(
        /** Referencia de la orden, usada luego para reembolsar. */
        String reference,
        /** Estado de la operación. */
        PayoutStatus status,
        /** Importe de la transferencia o del reembolso. */
        BigDecimal amount,
        /** Sucursal acreedora. */
        Integer sucursalId,
        /** Clave de idempotencia de la operación. */
        String idempotencyKey,
        /** Identificador simulado del proveedor. */
        String providerReference,
        /** Fecha de procesamiento. */
        LocalDateTime processedAt,
        /** Motivo de la operación. */
        String reason) {
}
