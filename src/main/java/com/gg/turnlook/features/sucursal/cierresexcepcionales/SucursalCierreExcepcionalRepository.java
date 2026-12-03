package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Consultas de cierres por sucursal y fecha. Todas filtran por el id de la
 * sucursal antes que por fecha, apoyándose en la restricción única
 * {@code (sucursal_id, fecha)}. Se usan tanto para configurar los cierres como
 * para responder disponibilidad sin recorrer día por día.
 */
public interface SucursalCierreExcepcionalRepository
        extends JpaRepository<SucursalCierreExcepcional, Integer> {

    /**
     * Comprueba si existe el cierre que bloquea una fecha concreta. Se expresa
     * como {@code COUNT > 0} para que la consulta devuelva directamente booleano
     * y no cargue la entidad.
     *
     * @param sucursalId sucursal a consultar
     * @param fecha fecha a comprobar
     * @return {@code true} si la sucursal está cerrada ese día
     */
    @Query("""
            SELECT COUNT(c) > 0 FROM SucursalCierreExcepcional c
            WHERE c.sucursal.id = :sucursalId
              AND c.fecha = :fecha
            """)
    boolean existsPorSucursalYFecha(
            @Param("sucursalId") Integer sucursalId,
            @Param("fecha") LocalDate fecha);

    /**
     * Todos los cierres de una sucursal, ordenados por fecha para que la
     * configuración devuelta al panel sea estable.
     *
     * @param sucursalId sucursal a consultar
     * @return cierres en orden cronológico ascendente
     */
    @Query("""
            SELECT c FROM SucursalCierreExcepcional c
            WHERE c.sucursal.id = :sucursalId
            ORDER BY c.fecha ASC
            """)
    List<SucursalCierreExcepcional> findPorSucursal(@Param("sucursalId") Integer sucursalId);

    /**
     * Proyección de fechas dentro de un rango cerrado por ambos extremos. Traer
     * solo {@code fecha} evita cargar entidades cuando lo que necesita el
     * calendario de disponibilidad es saber qué días están bloqueados.
     *
     * @param sucursalId sucursal a consultar
     * @param desde primera fecha incluida
     * @param hasta última fecha incluida
     * @return fechas cerradas del rango
     */
    @Query("""
            SELECT c.fecha FROM SucursalCierreExcepcional c
            WHERE c.sucursal.id = :sucursalId
              AND c.fecha >= :desde
              AND c.fecha <= :hasta
            """)
    List<LocalDate> findFechasPorSucursalEntre(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta);

    /**
     * Una sola consulta para todo el rango de disponibilidad, no una por día.
     * El resultado se convierte en {@link Set} para que cada consulta de una
     * fecha concreta sea constante y no dependa del tamaño del rango.
     *
     * @param sucursalId sucursal a consultar
     * @param desde primera fecha incluida
     * @param hasta última fecha incluida
     * @return fechas cerradas sin repetir
     */
    default Set<LocalDate> findFechasCerradas(Integer sucursalId,
                                              LocalDate desde, LocalDate hasta) {
        return findFechasPorSucursalEntre(sucursalId, desde, hasta).stream()
                .collect(Collectors.toSet());
    }
}
