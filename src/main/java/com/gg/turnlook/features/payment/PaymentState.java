package com.gg.turnlook.features.payment;

/** Estado del dinero en el proveedor. Independiente del estado del turno. */
public enum PaymentState {
    /** Cobro iniciado, aún sin resolución del proveedor. */
    CREATED,
    /** Pago autorizado pero todavía no capturado. */
    AUTHORIZED,
    /** Pago capturado: el dinero está en la cuenta central. */
    CAPTURED,
    /** Pago rechazado por el proveedor. */
    FAILED,
    /** Pago cancelado antes de su captura. */
    CANCELED,
    /** Pago devuelto al cliente. */
    REFUNDED,
    /** Contracargo informado por el proveedor. */
    CHARGED_BACK
}
