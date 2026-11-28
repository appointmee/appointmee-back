package com.gg.turnlook.features.servicio;

import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;



public interface ServicioRepository extends JpaRepository<Servicio, Integer> {

    List<Servicio> findByActivoTrue();

    // fotoPerfil viene con JOIN para no consultarla una vez por servicio.
    @EntityGraph(attributePaths = {"fotoPerfil"})
    @Query("SELECT s FROM Servicio s WHERE s.sucursal.id = :sucursalId AND s.activo = true AND s.sucursal.activo = true")
    List<Servicio> findBySucursalIdAndActivoTrue(@Param("sucursalId") Integer sucursalId);


    // Detalle de servicio: foto y sucursal con su categoria en una sola query,
    // que es todo lo que necesita ServicioResponseDTO.
    @EntityGraph(attributePaths = {"fotoPerfil", "sucursal", "sucursal.categoria"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConDetalle(@Param("id") Integer id);

    @EntityGraph(attributePaths = {"sucursal", "sucursal.empleador"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConSucursalYEmpleador(@Param("id") Integer id);

    @EntityGraph(attributePaths = {"sucursal", "sucursal.empleador", "empleadosHabilitados"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConAsignaciones(@Param("id") Integer id);

    @Query("""
            SELECT u.id
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.id = :servicioId
                AND u.activo = true
            """)
    List<Integer> findIdsEmpleadosHabilitadosActivos(@Param("servicioId") Integer servicioId);

    @Query("""
            SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.id = :servicioId
                AND u.id = :empleadoId
                AND u.activo = true
                AND s.activo = true
                AND s.sucursal.activo = true
            """)
    boolean existeAsignacionActiva(@Param("servicioId") Integer servicioId,
                                   @Param("empleadoId") Integer empleadoId);

    @Query("""
            SELECT DISTINCT s.id
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.sucursal.id = :sucursalId
                AND s.activo = true
                AND s.sucursal.activo = true
                AND u.activo = true
            """)
    List<Integer> findIdsServiciosConEmpleadosAsignados(@Param("sucursalId") Integer sucursalId);

    @Query("""
            SELECT COUNT(DISTINCT s.id)
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.sucursal.id = :sucursalId
                AND s.activo = true
                AND s.sucursal.activo = true
                AND u.activo = true
            """)
    long contarServiciosConEmpleadosAsignados(@Param("sucursalId") Integer sucursalId);

    @Query("""
            SELECT DISTINCT u.id
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.sucursal.id = :sucursalId
                AND s.id IN :serviciosIds
                AND s.activo = true
                AND u.activo = true
            """)
    List<Integer> findIdsEmpleadosAsignadosEnServicios(@Param("sucursalId") Integer sucursalId,
                                                       @Param("serviciosIds") Collection<Integer> serviciosIds);
}
