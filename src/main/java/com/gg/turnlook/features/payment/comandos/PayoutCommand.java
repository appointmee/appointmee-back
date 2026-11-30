package com.gg.turnlook.features.payment.comandos;

import java.math.BigDecimal;

/** Instrucción de pago a la sucursal acreedora (sin exponer proveedor). */
public record PayoutCommand(
        /** Importe a transferir a la sucursal. */
        BigDecimal amount,
        /** Sucursal acreedora del cobro centralizado. */
        Integer sucursalId,
        /** Referencia de la orden, enviada al proveedor de payouts. */
        String reference,
        /** Clave que evita ejecutar dos veces la misma liquidación. */
        String idempotencyKey) {
}
