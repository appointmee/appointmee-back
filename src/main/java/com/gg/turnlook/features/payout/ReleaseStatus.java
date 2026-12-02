package com.gg.turnlook.features.payout;

/** Estado de la orden interna de liberación hacia la sucursal, distinto de {@link PayoutStatus}. */
public enum ReleaseStatus {
    /** Orden creada, aún no confirmada. */
    PENDING,
    /** Importe liberado y asentado en el ledger. */
    RELEASED,
    /** Falló la liberación. */
    FAILED,
    /** Orden cancelada antes de la liberación, por ejemplo un turno cancelado. */
    CANCELED,
    /** Orden de reembolso (parcial o total) registrada y confirmada. */
    REFUNDED
}
