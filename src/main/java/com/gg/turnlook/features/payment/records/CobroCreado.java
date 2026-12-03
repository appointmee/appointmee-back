package com.gg.turnlook.features.payment.records;

import com.gg.turnlook.features.payment.PaymentState;


/** Resultado de dominio de un cobro iniciado. */
public record CobroCreado(
        /** Identificador de la preferencia en el proveedor. */
        String proveedorReferencia,
        /** URL de checkout que se devuelve al cliente. */
        String initPoint,
        /** Correlación enviada al proveedor y recuperada en el webhook. */
        String externalReference,
        /** Estado inicial del cobro, ya traducido al dominio. */
        PaymentState estado) {
}
