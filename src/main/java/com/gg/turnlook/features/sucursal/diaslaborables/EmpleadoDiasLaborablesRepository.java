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

    /// Configuraciones vigentes en otras sucursales, en una sola consulta para
    /// todos los empleados del cambio. Las filas huérfanas de empleados ya
    /// desvinculados no bloquean una asignación nueva.
    @Query("""
            SELECT d FROM EmpleadoDiasLaborables d
            WHERE d.id.empleadoId IN :empleadoIds
              AND d.id.sucursalId <> :sucursalId
              AND EXISTS (
                  SELECT 1 FROM Sucursal s
                  JOIN s.empleados e
                  WHERE s.id = d.id.sucursalId
                    AND e.id = d.id.empleadoId
              )
            """)
    List<EmpleadoDiasLaborables> findVigentesEnOtrasSucursales(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoIds") Collection<Integer> empleadoIds);
}
