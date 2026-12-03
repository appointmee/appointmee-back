package com.gg.turnlook.features.payout;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Resultado persistido de una orden de pago simulada. */
@Entity
@Table(name = "payout_operations")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PayoutOperation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Referencia de la orden; única para poder consultar el estado después. */
    @Column(nullable = false, unique = true, length = 100)
    private String reference;

    /** Estado de {@link PayoutStatus} persistido como texto. */
    @Column(nullable = false, length = 30)
    private String status;

    /** Importe transferido o reembolsado. */
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    /** Sucursal acreedora del importe. */
    @Column(name = "sucursal_id", nullable = false)
    private Integer sucursalId;

    /** Clave única que evita ejecutar dos veces la misma operación. */
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    /** Identificador simulado del proveedor, devuelto en el resultado. */
    @Column(name = "provider_reference", nullable = false, length = 100)
    private String providerReference;

    /** Fecha de procesamiento de la operación. */
    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;

    /** Motivo de la liquidación o del reembolso. */
    @Column(length = 100)
    private String reason;
}
