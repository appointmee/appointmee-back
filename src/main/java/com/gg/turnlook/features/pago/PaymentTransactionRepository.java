package com.gg.turnlook.features.pago;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Consultas sobre las transacciones informadas por el proveedor para cada cobro. */
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    /** Transacciones de un cobro en orden de inserción; conserva el historial del proveedor. */
    List<PaymentTransaction> findByPagoIdOrderByIdAsc(Integer pagoId);

    /**
     * Verifica que una transacción del proveedor ya esté registrada para el cobro.
     *
     * @param pagoId cobro asociado
     * @param providerTransactionId identificador de la transacción en el proveedor
     * @return {@code true} si ya existe, para no duplicarla
     */
    boolean existsByPagoIdAndProviderTransactionId(Integer pagoId, String providerTransactionId);
}
