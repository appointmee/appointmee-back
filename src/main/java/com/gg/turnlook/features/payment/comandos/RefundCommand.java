package com.gg.turnlook.features.payment.comandos;

import java.math.BigDecimal;

/** Instrucción de reembolso de una orden de pago. */
public record RefundCommand(
        /** Referencia de la orden de pago original sobre la que se aplica el reembolso. */
        String payoutReference,
        /** Importe a devolver; puede ser parcial. */
        BigDecimal amount,
        /** Motivo registrado en el resultado de la operación. */
        String reason,
        /** Clave que evita repetir el mismo reembolso. */
        String idempotencyKey) {
}
