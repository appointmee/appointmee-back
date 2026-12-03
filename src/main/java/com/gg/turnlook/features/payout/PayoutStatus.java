package com.gg.turnlook.features.payout;

/** Estado de una orden de pago hacia la sucursal. */
public enum PayoutStatus {
    /** Orden registrada, sin resolución del adapter. */
    PENDING,
    /** Transferencia a la sucursal completada. */
    PAID,
    /** Operación rechazada o sin orden previa al reembolsar. */
    FAILED,
    /** Importe devuelto al cliente. */
    REFUNDED
}
