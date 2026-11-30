package com.gg.turnlook.features.payment;

import com.gg.turnlook.features.payment.comandos.PayoutCommand;
import com.gg.turnlook.features.payment.comandos.RefundCommand;
import com.gg.turnlook.features.payment.records.PayoutResult;
import com.gg.turnlook.features.payout.PayoutStatus;


import java.math.BigDecimal;
import java.util.UUID;

/**
 * Puerto de liquidación. En la tesis se implementa con un adapter simulado;
 * el dominio no sabe si el dinero se mueve realmente o no.
 */
public interface PayoutProvider {

    /**
     * Ejecuta (o simula) una transferencia a la sucursal acreedora.
     *
     * @param command importe, sucursal, referencia y clave de idempotencia
     * @return resultado con referencia del proveedor y estado final
     */
    PayoutResult pay(PayoutCommand command);

    /**
     * Consulta el estado de una orden de pago por su referencia interna.
     *
     * @param payoutReference referencia de la orden enviada al proveedor
     * @return estado actual, o {@link PayoutStatus#PENDING} si no se encuentra
     */
    PayoutStatus getStatus(String payoutReference);

    /**
     * Revierte una orden previamente pagada.
     *
     * @param command referencia de la orden, importe, motivo y clave de idempotencia
     * @return resultado del reembolso
     */
    PayoutResult refund(RefundCommand command);

    /** Firma directa del contrato; delega en el comando para no duplicar lógica. */
    default PayoutResult pay(BigDecimal amount, Integer sucursalId, String reference,
                             String idempotencyKey) {
        return pay(new PayoutCommand(amount, sucursalId, reference, idempotencyKey));
    }

    /** Firma directa del contrato; genera una clave de idempotencia nueva. */
    default PayoutResult refund(String reference, BigDecimal amount) {
        return refund(new RefundCommand(reference, amount, "Reembolso solicitado",
                UUID.randomUUID().toString()));
    }
}
