package com.gg.turnlook.features.ledger;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio del ledger. La entidad es {@code @Immutable} y tiene un @PreRemove
 * que bloquea borrados: en la práctica es append-only.
 */
public interface FinancialOperationRepository extends JpaRepository<FinancialOperation, Long> {

    /** Historial de un pago en orden cronológico; el ID conserva el orden de la cadena. */
    List<FinancialOperation> findAllByPagoIdOrderByIdAsc(Integer pagoId);

    /**
     * Último asiento global, necesario para enlazar el hash del siguiente.
     *
     * @return el asiento con mayor ID, si hay alguno
     */
    Optional<FinancialOperation> findTopByOrderByIdDesc();
}
