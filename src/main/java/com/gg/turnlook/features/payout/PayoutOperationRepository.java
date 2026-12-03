package com.gg.turnlook.features.payout;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistencia de los resultados de payouts simulados; ambas claves son únicas. */
public interface PayoutOperationRepository extends JpaRepository<PayoutOperation, Long> {

    /**
     * Recupera la operación por la clave enviada al adapter.
     *
     * @param idempotencyKey clave de idempotencia de la orden
     * @return la operación, si ya se registró
     */
    Optional<PayoutOperation> findByIdempotencyKey(String idempotencyKey);

    /**
     * Recupera la operación por la referencia de la orden.
     *
     * @param reference referencia conocida por el llamador
     * @return la operación, si existe
     */
    Optional<PayoutOperation> findByReference(String reference);
}
