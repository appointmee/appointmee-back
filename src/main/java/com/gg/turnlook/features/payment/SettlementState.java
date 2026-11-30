package com.gg.turnlook.features.payment;

/** Estado de la liquidación interna hacia la sucursal (opción C). */
public enum SettlementState {
    /** Aún no hay importe liquidable a la sucursal. */
    NOT_DUE,
    /** Importe capturado y retenido a la espera de la liquidación. */
    HELD_POLICY,
    /** Liquidación solicitada al proveedor de payouts, sin confirmación. */
    RELEASE_PENDING,
    /** Importe transferido a la sucursal acreedora. */
    RELEASED,
    /** Reembolso solicitado, sin confirmación. */
    REFUND_PENDING,
    /** Importe reembolsado al cliente. */
    REFUNDED
}
