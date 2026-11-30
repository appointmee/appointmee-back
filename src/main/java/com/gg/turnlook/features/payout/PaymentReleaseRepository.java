package com.gg.turnlook.features.payout;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Historial de órdenes de liquidación hacia las sucursales acreedoras. */
public interface PaymentReleaseRepository extends JpaRepository<PaymentRelease, Long> {

    /**
     * Verifica si ya se registró una orden con esa clave; se usa antes de pagar.
     *
     * @param idempotencyKey clave derivada del pago
     * @return {@code true} si la liquidación ya fue solicitada
     */
    boolean existsByIdempotencyKey(String idempotencyKey);

    /**
     * Recupera la orden por su clave de idempotencia.
     *
     * @param idempotencyKey clave única de la orden
     * @return la orden, si existe
     */
    Optional<PaymentRelease> findByIdempotencyKey(String idempotencyKey);

    /** Órdenes de un pago en orden de creación; la primera provee la referencia a reembolsar. */
    List<PaymentRelease> findByPagoIdOrderByIdAsc(Integer pagoId);

    /** Órdenes en un estado determinado, para consultas de seguimiento. */
    List<PaymentRelease> findByStatus(ReleaseStatus status);

    /**
     * Historial de reembolsos (parciales y totales) de un pago, en orden de creación.
     *
     * @param pagoId pago consultado
     * @param status estado de la orden, normalmente {@code REFUNDED}
     * @return órdenes que coinciden con el pago y el estado
     */
    List<PaymentRelease> findByPagoIdAndStatusOrderByIdAsc(Integer pagoId, ReleaseStatus status);
}
