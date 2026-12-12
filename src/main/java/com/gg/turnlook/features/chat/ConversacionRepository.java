package com.gg.turnlook.features.chat;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a las conversaciones; la unicidad por turno se resuelve aquí y en el índice de la tabla. */
public interface ConversacionRepository extends JpaRepository<Conversacion, Integer> {

    @EntityGraph(attributePaths = {"sucursal.fotoPerfil", "turno.servicio", "turno.cliente", "turno.empleado"})
    Optional<Conversacion> findDetalleById(Integer id);

    /**
     * Devuelve la conversación de un turno, si ya fue creada.
     * Permite que la creación sea idempotente: dos llamadas para el mismo turno
     * reutilizan la conversación existente en lugar de generar otra.
     *
     * @param turnoId identificador del turno origen
     * @return la conversación asociada, o {@code Optional.empty()} si aún no existe
     */
    Optional<Conversacion> findByTurnoId(Integer turnoId);
}
