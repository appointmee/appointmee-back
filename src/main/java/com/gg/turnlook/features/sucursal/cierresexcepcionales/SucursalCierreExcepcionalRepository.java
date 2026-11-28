package com.gg.turnlook.features.sucursal.cierresexcepcionales;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SucursalCierreExcepcionalRepository
        extends JpaRepository<SucursalCierreExcepcional, Integer> {

    @Query("""
            SELECT COUNT(c) > 0 FROM SucursalCierreExcepcional c
            WHERE c.sucursal.id = :sucursalId
              AND c.fecha = :fecha
            """)
    boolean existsPorSucursalYFecha(
            @Param("sucursalId") Integer sucursalId,
            @Param("fecha") LocalDate fecha);

    @Query("""
            SELECT c FROM SucursalCierreExcepcional c
            WHERE c.sucursal.id = :sucursalId
            ORDER BY c.fecha ASC
            """)
    List<SucursalCierreExcepcional> findPorSucursal(@Param("sucursalId") Integer sucursalId);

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

    /// Una sola consulta para todo el rango de disponibilidad, no una por dia.
    default Set<LocalDate> findFechasCerradas(Integer sucursalId,
                                              LocalDate desde, LocalDate hasta) {
        return findFechasPorSucursalEntre(sucursalId, desde, hasta).stream()
                .collect(Collectors.toSet());
    }
}
