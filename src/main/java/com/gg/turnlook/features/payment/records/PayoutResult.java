package com.gg.turnlook.features.payment.records;

import com.gg.turnlook.features.payout.PayoutStatus;


import java.time.LocalDateTime;

/** Resultado de una operación de pago o reembolso. */
public record PayoutResult(
        /** Referencia de la orden enviada al proveedor de payouts. */
        String reference,
        /** Estado de la operación al finalizar. */
        PayoutStatus status,
        /** Identificador devuelto por el proveedor, nulo si la operación falló sin registrarse. */
        String providerReference,
        /** Fecha de procesamiento informada por el adaptador. */
        LocalDateTime processedAt) {
}
