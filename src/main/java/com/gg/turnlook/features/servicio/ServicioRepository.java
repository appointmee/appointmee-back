package com.gg.turnlook.features.servicio;

import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;



/**
 * Repositorio de servicios. Las consultas de lectura excluyen servicios dados
 * de baja y sucursales inactivas, y precargan solo las relaciones que necesita
 * cada respuesta, para evitar consultas adicionales por entidad (N+1).
 */
public interface ServicioRepository extends JpaRepository<Servicio, Integer> {

    /**
     * Servicios activos de cualquier sucursal, devueltos como entidades.
     * Actualmente no es usada por el servicio principal.
     *
     * @return lista de servicios vigentes
     */
    List<Servicio> findByActivoTrue();

    /**
     * Servicios vigentes de una sucursal vigente. El EntityGraph trae la foto
     * en la misma consulta porque el listado la muestra para cada servicio.
     *
     * @param sucursalId identificador de la sucursal
     * @return servicios activos de esa sucursal
     */
    @EntityGraph(attributePaths = {"fotoPerfil"})
    @Query("SELECT s FROM Servicio s WHERE s.sucursal.id = :sucursalId AND s.activo = true AND s.sucursal.activo = true")
    List<Servicio> findBySucursalIdAndActivoTrue(@Param("sucursalId") Integer sucursalId);


    /**
     * Detalle de un servicio: foto, sucursal y categoría en una sola consulta,
     * que es lo que construye {@code ServicioResponseDTO}.
     *
     * @param id identificador del servicio
     * @return el servicio con esas relaciones, o vacío si está dado de baja
     */
    @EntityGraph(attributePaths = {"fotoPerfil", "sucursal", "sucursal.categoria"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConDetalle(@Param("id") Integer id);

    /**
     * Servicio con su sucursal y el empleador de esta, para validar permisos de
     * gestión y obtener el id de sucursal en el listado de empleados asignados.
     *
     * @param id identificador del servicio
     * @return el servicio vigente con esas relaciones, o vacío si no existe
     */
    @EntityGraph(attributePaths = {"sucursal", "sucursal.empleador"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConSucursalYEmpleador(@Param("id") Integer id);

    /**
     * Servicio con las asignaciones ya cargadas, para reemplazar el conjunto
     * completo de empleados habilitados sin una consulta por asignación.
     *
     * @param id identificador del servicio
     * @return el servicio vigente con asignaciones, o vacío si no existe
     */
    @EntityGraph(attributePaths = {"sucursal", "sucursal.empleador", "empleadosHabilitados"})
    @Query("SELECT s FROM Servicio s WHERE s.id = :id AND s.activo = true AND s.sucursal.activo = true")
    Optional<Servicio> findByIdConAsignaciones(@Param("id") Integer id);

    /**
     * Ids de los empleados activos asignados al servicio. Se usa para marcar
     * quién está asignado en el listado de la sucursal y para filtrar los
     * empleados disponibles para reserva.
     * No filtra la vigencia del servicio ni de la sucursal: sus llamadores ya
     * resolvieron el servicio con una consulta que sí aplica esos filtros;
     * {@link #existeAsignacionActiva(Integer, Integer)} los aplica al validar turnos.
     *
     * @param servicioId identificador del servicio
     * @return ids de empleados habilitados y activos
     */
    @Query("""
            SELECT u.id
            FROM Servicio s
            JOIN s.empleadosHabilitados u
            WHERE s.id = :servicioId
                AND u.activo = true
            """)
    List<Integer> findIdsEmpleadosHabilitadosActivos(@Param("servicioId") Integer servicioId);

    /**
     * Comprueba en la base de datos que exista la asignación de un empleado
     * activo a un servicio vigente de una sucursal vigente. El CASE sobre COUNT
     * devuelve un booleano en JPQL, en vez de traer entidades o filas.
     * Es la condición que exige TurnoService al reservar y al consultar
     * disponibilidad.
     *
     * @param servicioId identificador del servicio
     * @param empleadoId identificador del empleado
     * @return {@code true} si la asignación existe y todas las partes están activas
     */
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

    /**
     * Ids de servicios de una sucursal que tienen al menos un empleado activo
     * asignado. DISTINCT evita repetir un servicio por cada asignado. Hoy no
     * es usada por el servicio principal.
     *
     * @param sucursalId identificador de la sucursal
     * @return ids de servicios vigentes con asignaciones activas
     */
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

    /**
     * Conteo agregado de servicios con asignaciones activas, con el mismo
     * filtro que {@code findIdsServiciosConEmpleadosAsignados}; COUNT(DISTINCT)
     * impide contar dos veces un servicio con varios empleados. Hoy no es usada.
     *
     * @param sucursalId identificador de la sucursal
     * @return cantidad de servicios vigentes con asignaciones activas
     */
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

    /**
     * Ids de empleados activos asignados a cualquiera de los servicios pedidos
     * de una sucursal. DISTINCT agrupa las asignaciones repetidas. Hoy no es
     * usada por el servicio principal.
     *
     * @param sucursalId identificador de la sucursal
     * @param serviciosIds ids de los servicios a considerar
     * @return ids de empleados asignados a esos servicios
     */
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
