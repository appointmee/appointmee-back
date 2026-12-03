package com.gg.turnlook.features.pago;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Transacción devuelta por el proveedor para un cobro. */
@Entity
@Table(name = "payment_transactions")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pago_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Pago pago;

    /** Identificador de la transacción en el proveedor; evita duplicarla al sincronizar. */
    @Column(name = "provider_transaction_id", nullable = false, length = 100)
    private String providerTransactionId;

    /** Importe informado por el proveedor para esa transacción. */
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    /** Estado crudo del proveedor, separado del estado traducido del pago. */
    @Column(length = 50)
    private String status;

    /** Detalle del estado crudo; ayuda a diagnosticar rechazos sin ensuciar el dominio. */
    @Column(name = "status_detail", length = 80)
    private String statusDetail;

    /** Medio de pago informado por el proveedor, por ejemplo tarjeta o cuenta. */
    @Column(name = "payment_method", length = 50)
    private String paymentMethod;

    /** Cantidad de cuotas, cuando el medio de pago la informa. */
    private Integer installments;
}
