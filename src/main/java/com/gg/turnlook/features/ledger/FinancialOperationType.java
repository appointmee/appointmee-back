package com.gg.turnlook.features.ledger;

/** Tipos de asiento del ledger financiero. */
public enum FinancialOperationType {
    /** Alta del cobro centralizado. */
    CREATED,
    PAYMENT_FAILED,
    /** Pago aprobado por el proveedor. */
    APPROVED,
    /** Pago rechazado por el proveedor antes de la captura. */
    PAYMENT_FAILED,
    /** Retención del importe a la espera de liquidación. */
    DEBIT_REGISTERED,
    /** Solicitud de transferencia a la sucursal. */
    RELEASE_REQUESTED,
    /** Transferencia confirmada a la sucursal. */
    RELEASED,
    /** Solicitud de reembolso al cliente. */
    REFUND_REQUESTED,
    /** Reembolso confirmado. */
    REFUNDED,
    /** Fallo de la transferencia a la sucursal. */
    RELEASE_FAILED,
    /** Contracargo informado por el proveedor. */
    CHARGED_BACK
}
