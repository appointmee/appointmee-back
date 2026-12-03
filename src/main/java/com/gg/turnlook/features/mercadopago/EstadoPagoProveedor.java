package com.gg.turnlook.features.mercadopago;

import com.gg.turnlook.features.payment.PaymentState;

/** Estados del proveedor traducidos al dominio. Ningún valor del SDK se expone hacia afuera. */
public enum EstadoPagoProveedor {
    APPROVED,
    REJECTED,
    PENDING,
    CHARGED_BACK,
    UNKNOWN;

    /**
     * Traducción al estado financiero del dominio (no al estado del turno).
     *
     * @return estado del pago ya desacoplado del proveedor
     */
    public PaymentState aPaymentState() {
        return switch (this) {
            case APPROVED -> PaymentState.CAPTURED;
            case REJECTED -> PaymentState.FAILED;
            case PENDING -> PaymentState.AUTHORIZED;
            case CHARGED_BACK -> PaymentState.CHARGED_BACK;
            case UNKNOWN -> PaymentState.CREATED;
        };
    }

    /**
     * Traduce el estado crudo informado por Mercado Pago a un valor del dominio.
     *
     * <p>{@code statusDetail} se recibe por completitud pero no interviene en la
     * traducción actual: los motivos de rechazo no cambian el estado financiero.</p>
     *
     * @param status estado devuelto por el proveedor
     * @param statusDetail detalle adicional del proveedor, actualmente no utilizado
     * @return estado traducido, o {@link #UNKNOWN} si no se reconoce
     */
    public static EstadoPagoProveedor desdeProveedor(String status, String statusDetail) {
        if (status == null || status.isBlank()) {
            return UNKNOWN;
        }
        return switch (status.toLowerCase()) {
            case "approved", "accredited", "processed" -> APPROVED;
            case "rejected", "failed", "cancelled", "canceled" -> REJECTED;
            case "charged_back" -> CHARGED_BACK;
            case "pending", "in_process", "action_required", "processing", "authorized" -> PENDING;
            default -> UNKNOWN;
        };
    }
}
