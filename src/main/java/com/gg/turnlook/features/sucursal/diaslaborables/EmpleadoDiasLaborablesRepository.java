package com.gg.turnlook.features.sucursal.diaslaborables;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmpleadoDiasLaborablesRepository
        extends JpaRepository<EmpleadoDiasLaborables, EmpleadoDiasLaborablesId> {

    /// Una sola consulta para configurar la pantalla completa de empleados.
    @Query("SELECT d FROM EmpleadoDiasLaborables d WHERE d.id.sucursalId = :sucursalId")
    List<EmpleadoDiasLaborables> findPorSucursal(@Param("sucursalId") Integer sucursalId);

    @Query("""
            SELECT d FROM EmpleadoDiasLaborables d
            WHERE d.id.sucursalId = :sucursalId
              AND d.id.empleadoId IN :empleadoIds
            """)
    List<EmpleadoDiasLaborables> findPorSucursalYEmpleados(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoIds") Collection<Integer> empleadoIds);

    @Query("""
            SELECT d FROM EmpleadoDiasLaborables d
            WHERE d.id.sucursalId = :sucursalId
              AND d.id.empleadoId = :empleadoId
            """)
    Optional<EmpleadoDiasLaborables> findConfiguracion(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoId") Integer empleadoId);
}
