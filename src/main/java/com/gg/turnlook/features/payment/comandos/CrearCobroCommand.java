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
        String idempotencyKey) {
}
