package com.gg.turnlook.features.payout;

import java.util.Optional;
import org.springframework.stereotype.Component;

/** Persiste los resultados de liquidación en PostgreSQL (o H2 en tests). */
@Component
public class JpaPayoutStore implements PayoutStore {

    private final PayoutOperationRepository repository;

    public JpaPayoutStore(PayoutOperationRepository repository) {
        this.repository = repository;
    }

    /**
     * Busca el resultado por su clave de idempotencia.
     *
     * @param idempotencyKey clave de la orden
     * @return registro ya persistido, si existe
     */
    @Override
    public Optional<PayoutRecord> findByIdempotencyKey(String idempotencyKey) {
        return repository.findByIdempotencyKey(idempotencyKey).map(this::mapear);
    }

    /**
     * Busca el resultado por la referencia de la orden.
     *
     * @param reference referencia del payout
     * @return registro ya persistido, si existe
     */
    @Override
    public Optional<PayoutRecord> findByReference(String reference) {
        return repository.findByReference(reference).map(this::mapear);
    }

    /**
     * Inserta una operación nueva; no actualiza registros existentes.
     *
     * <p>Se usa {@code saveAndFlush} para que la restricción única de idempotencia se
     * valide de inmediato y no quede diferida al cierre de la transacción.</p>
     *
     * @param record resultado a persistir
     * @return registro persistido
     */
    @Override
    public PayoutRecord save(PayoutRecord record) {
        PayoutOperation operacion = new PayoutOperation();
        operacion.setReference(record.reference());
        operacion.setStatus(record.status().name());
        operacion.setAmount(record.amount());
        operacion.setSucursalId(record.sucursalId());
        operacion.setIdempotencyKey(record.idempotencyKey());
        operacion.setProviderReference(record.providerReference());
        operacion.setProcessedAt(record.processedAt());
        operacion.setReason(record.reason());
        return mapear(repository.saveAndFlush(operacion));
    }

    /**
     * Convierte la entidad JPA a un registro del dominio del adapter.
     *
     * @param operacion fila persistida
     * @return registro sin dependencias de JPA
     */
    private PayoutRecord mapear(PayoutOperation operacion) {
        return new PayoutRecord(
                operacion.getReference(),
                PayoutStatus.valueOf(operacion.getStatus()),
                operacion.getAmount(),
                operacion.getSucursalId(),
                operacion.getIdempotencyKey(),
                operacion.getProviderReference(),
                operacion.getProcessedAt(),
                operacion.getReason());
    }
}
