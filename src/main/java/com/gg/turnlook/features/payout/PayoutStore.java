package com.gg.turnlook.features.payout;

import java.util.Optional;

/** Almacén de resultados de liquidación; desacopla el adapter de la persistencia. */
public interface PayoutStore {

    /**
     * Busca un resultado ya registrado con la misma clave de idempotencia.
     *
     * @param idempotencyKey clave de la orden o del reembolso
     * @return el resultado previo, si existe
     */
    Optional<PayoutRecord> findByIdempotencyKey(String idempotencyKey);

    /**
     * Busca un resultado por la referencia de la orden.
     *
     * @param reference referencia enviada al proveedor de payouts
     * @return el resultado, si existe
     */
    Optional<PayoutRecord> findByReference(String reference);

    /**
     * Guarda el resultado de la operación.
     *
     * @param record resultado con referencia, estado y clave de idempotencia
     * @return registro persistido, con los valores normalizados por el store
     */
    PayoutRecord save(PayoutRecord record);
}
