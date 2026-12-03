package com.gg.turnlook.features.pago.dto;

import com.gg.turnlook.features.pago.PaymentState;
import com.gg.turnlook.features.pago.SettlementState;
import com.gg.turnlook.features.payment.PaymentState;
import com.gg.turnlook.features.payment.SettlementState;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Contrato público de un cobro centralizado. No expone secretos del proveedor. */
public record PagoResponseDTO(
        /** Identificador interno del cobro. */
        Integer id,
        /** Turno asociado al cobro. */
        Integer turnoId,
        /** Fecha del turno, tomada de la entidad Turno. */
        LocalDateTime fechaTurno,
        /** Nombre del servicio contratado. */
        String nombreServicio,
        /** Sucursal acreedora del importe. */
        Integer sucursalId,
        /** Nombre de la sucursal acreedora. */
        String nombreSucursal,
        /** Importe cobrado. */
        BigDecimal monto,
        /** Moneda ISO del importe. */
        String moneda,
        /** Estado del dinero en el proveedor. */
        PaymentState paymentState,
        /** Estado de la liquidación hacia la sucursal. */
        SettlementState settlementState,
        /** Identificador del pago en el proveedor; nunca incluye credenciales. */
        String providerPaymentId,
        /** Correlación enviada al proveedor. */
        String externalReference,
        /** Alta del cobro en AppointMee. */
        LocalDateTime createdAt,
        /** Momento en que se capturó el pago, si aplica. */
        LocalDateTime capturedAt) {
}
