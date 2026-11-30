package com.gg.turnlook.features.sucursal.diaslaborables;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Consultas de la configuración por su clave compuesta. Todos los filtros
 * acceden a {@code d.id.sucursalId} o {@code d.id.empleadoId}, ya que no hay un
 * campo sucursal/empleado directo en la entidad. Se usan para cargar pantallas
 * completas y para validar solapamientos con una sola consulta.
 */
public interface EmpleadoDiasLaborablesRepository
        extends JpaRepository<EmpleadoDiasLaborables, EmpleadoDiasLaborablesId> {

    /**
     * Una sola consulta para configurar la pantalla completa de empleados.
     *
     * @param sucursalId sucursal cuyas configuraciones se listan
     * @return configuraciones de todos sus empleados
     */
    @Query("SELECT d FROM EmpleadoDiasLaborables d WHERE d.id.sucursalId = :sucursalId")
    List<EmpleadoDiasLaborables> findPorSucursal(@Param("sucursalId") Integer sucursalId);

    /**
     * Configuraciones de varios empleados de una sucursal en una sola consulta,
     * para no recurrir a una lectura por empleado al armar el listado.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoIds empleados incluidos en la pantalla o en el cambio
     * @return configuraciones existentes; quienes no tienen fila no aparecen
     */
    @Query("""
            SELECT d FROM EmpleadoDiasLaborables d
            WHERE d.id.sucursalId = :sucursalId
              AND d.id.empleadoId IN :empleadoIds
            """)
    List<EmpleadoDiasLaborables> findPorSucursalYEmpleados(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoIds") Collection<Integer> empleadoIds);

    /**
     * Configuración puntual por la clave compuesta {@code (sucursal, empleado)}.
     * Ausencia de fila significa que el empleado no trabaja ningún día allí.
     *
     * @param sucursalId sucursal a consultar
     * @param empleadoId empleado a consultar
     * @return configuración, o vacío si nunca se guardó
     */
    @Query("""
            SELECT d FROM EmpleadoDiasLaborables d
            WHERE d.id.sucursalId = :sucursalId
              AND d.id.empleadoId = :empleadoId
            """)
    Optional<EmpleadoDiasLaborables> findConfiguracion(
            @Param("sucursalId") Integer sucursalId,
            @Param("empleadoId") Integer empleadoId);

    /**
     * Configuraciones vigentes en otras sucursales, en una sola consulta para
     * todos los empleados del cambio. El EXISTS comprueba que la vinculación
     * sigue activa, de modo que las filas huérfanas de empleados ya
     * desvinculados no bloqueen una asignación nueva.
     *
     * @param sucursalId sucursal que se está configurando; se excluye del resultado
     * @param empleadoIds empleados incluidos en el cambio
     * @return configuraciones de esos empleados en otras sucursales vigentes
     */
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
