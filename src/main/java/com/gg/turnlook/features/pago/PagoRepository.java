package com.gg.turnlook.features.pago;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a los cobros centralizados; las búsquedas por referencia son claves de correlación. */
public interface PagoRepository extends JpaRepository<Pago, Integer> {

    /**
     * Recupera el cobro por su referencia externa, única en la tabla.
     *
     * @param externalReference correlación enviada al proveedor
     * @return el cobro, si existe
     */
    Optional<Pago> findByExternalReference(String externalReference);

    /**
     * Recupera un cobro por su clave de idempotencia, también única.
     *
     * @param idempotencyKey clave enviada al proveedor en cada escritura
     * @return el cobro, si existe
     */
    Optional<Pago> findByIdempotencyKey(String idempotencyKey);

    /** Historial de cobros de un turno, del más reciente al más antiguo. */
    List<Pago> findByTurnoIdOrderByCreatedAtDesc(Integer turnoId);

    /** Cobros de una sucursal acreedora, del más reciente al más antiguo. */
    List<Pago> findBySucursalIdOrderByCreatedAtDesc(Integer sucursalId);

    /** Cobros cuyo turno pertenece al cliente con ese email. */
    List<Pago> findByTurnoClienteEmail(String email);

    /** Cobros de un conjunto de sucursales; evita cargar las entidades para filtrar. */
    List<Pago> findBySucursalIdIn(List<Integer> sucursalIds);

    /**
     * Indica si ya existe un cobro con esa referencia externa.
     *
     * @param externalReference correlación a verificar
     * @return {@code true} si la referencia ya está registrada
     */
    boolean existsByExternalReference(String externalReference);
}
