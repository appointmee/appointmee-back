package com.gg.turnlook.features.payment.comandos;

import java.math.BigDecimal;

/** Comando de dominio para iniciar un cobro. No contiene tipos del proveedor. */
public record CrearCobroCommand(
        /** Identificador enviado como referencia externa; en el flujo heredado es el turnoId. */
        Integer pagoId,
        /** Importe a cobrar. */
        BigDecimal monto,
        /** Moneda ISO del importe, por ejemplo {@code ARS}. */
        String moneda,
        /** Descripción del ítem enviado al checkout. */
        String descripcion,
        /** Email del pagador, usado como payer en la preferencia. */
        String emailPagador,
        /** Clave enviada al proveedor para no duplicar el cobro ante reintentos. */
        String idempotencyKey,
        /** Sucursal que recibe el cobro; permite seleccionar su cuenta de proveedor. */
        Integer sucursalId) {

    /** Constructor compatible con integraciones que todavía no informan sucursal. */
    public CrearCobroCommand(Integer pagoId, BigDecimal monto, String moneda, String descripcion,
                             String emailPagador, String idempotencyKey) {
        this(pagoId, monto, moneda, descripcion, emailPagador, idempotencyKey, null);
    }
}
