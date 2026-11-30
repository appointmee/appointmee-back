package com.gg.turnlook.features.payment.records;

import com.gg.turnlook.features.payment.PaymentState;


/** Estado consultado al proveedor, ya traducido al lenguaje del dominio. */
public record PagoProveedor(
        /** Identificador del pago en el proveedor. */
        String proveedorReferencia,
        /** Correlación del cobro; en el contrato heredado identifica el turno. */
        String externalReference,
        /** Estado ya traducido a {@link PaymentState}. */
        PaymentState estado) {
}
