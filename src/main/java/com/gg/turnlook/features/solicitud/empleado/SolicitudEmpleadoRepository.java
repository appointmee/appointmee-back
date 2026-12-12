package com.gg.turnlook.features.solicitud.empleado;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniPropiaDTO;
import com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniSucursalDTO;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;






/**
 * Acceso a las invitaciones de empleado. Los listados proyectan solo los campos
 * del resumen y excluyen las solicitudes de sucursales dadas de baja; el detalle
 * precarga con EntityGraph las relaciones que necesitan la respuesta y la decisión.
 */
public interface SolicitudEmpleadoRepository extends JpaRepository<SolicitudEmpleado, Integer> {


    // Consulta anterior a la optimización. Reemplazada por findPageMiniBySucursalId.
    // List<SolicitudEmpleado> findBySucursalId(Integer sucursalId);

    /**
     * Invitaciones enviadas por una sucursal, paginadas y proyectadas con el
     * nombre del invitado. Exige {@code sucursal.activo = true} tanto en el
     * contenido como en el {@code countQuery}, para que el total coincida con
     * lo que se puede ver. El id desempata la fecha y estabiliza la paginación.
     *
     * @param sucursalId identificador de la sucursal que envió las invitaciones
     * @param pageable página y tamaño aplicados por Spring Data
     * @return página de resúmenes, de la fecha más reciente a la más antigua
     */
    @Query(value = """
                SELECT new com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniSucursalDTO(
                    s.id, s.empleado.nombre, s.empleado.apellido, s.fechaSolicitud)
                FROM SolicitudEmpleado s
                WHERE s.sucursal.id = :sucursalId
                    AND s.sucursal.activo = true
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """,
            countQuery = """
                SELECT COUNT(s) FROM SolicitudEmpleado s
                WHERE s.sucursal.id = :sucursalId
                    AND s.sucursal.activo = true
            """)
    Page<SolicitudEmpleadoMiniSucursalDTO> findPageMiniBySucursalId(
            @Param("sucursalId") Integer sucursalId,
            Pageable pageable);


    // Consulta anterior a la optimización. Reemplazada por findMiniByEmpleadoEmail.
    // List<SolicitudEmpleado> findByEmpleadoEmail(String empleadoEmail);

    /**
     * Resúmenes de las invitaciones recibidas por un usuario, con el nombre de
     * la sucursal. El {@code Pageable} limita el contenido (vista previa) sin
     * calcular metadatos de página; solo se incluyen sucursales activas.
     *
     * @param empleadoEmail email del usuario invitado
     * @param pageable desplazamiento y límite de la consulta
     * @return resúmenes ordenados por fecha y id descendentes
     */
    @Query("""
                SELECT new com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniPropiaDTO(
                    s.id, s.sucursal.nombre, s.fechaSolicitud)
                FROM SolicitudEmpleado s
                WHERE s.empleado.email = :empleadoEmail
                    AND s.sucursal.activo = true
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """)
    List<SolicitudEmpleadoMiniPropiaDTO> findMiniByEmpleadoEmail(
            @Param("empleadoEmail") String empleadoEmail,
            Pageable pageable);

    /**
     * Historial paginado de invitaciones recibidas. El conteo ignora también
     * las sucursales dadas de baja, igual que la consulta de contenido.
     *
     * @param empleadoEmail email del usuario invitado
     * @param pageable página y tamaño aplicados por Spring Data
     * @return página de resúmenes del invitado
     */
    @Query(value = """
                SELECT new com.gg.turnlook.features.solicitud.empleado.dto.SolicitudEmpleadoMiniPropiaDTO(
                    s.id, s.sucursal.nombre, s.fechaSolicitud)
                FROM SolicitudEmpleado s
                WHERE s.empleado.email = :empleadoEmail
                    AND s.sucursal.activo = true
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """,
            countQuery = """
                SELECT COUNT(s) FROM SolicitudEmpleado s
                WHERE s.empleado.email = :empleadoEmail
                    AND s.sucursal.activo = true
            """)
    Page<SolicitudEmpleadoMiniPropiaDTO> findPageByEmpleadoEmail(
            @Param("empleadoEmail") String empleadoEmail,
            Pageable pageable);


    /**
     * Detalle de la invitación en una sola consulta: el EntityGraph precarga
     * empleado, foto, sucursal, categoría y empleador, que usa el DTO y las
     * comprobaciones de permiso. La condición de sucursal activa excluye las
     * invitaciones de sucursales dadas de baja.
     *
     * @param id identificador de la invitación
     * @return la solicitud con sus relaciones, o vacío si no existe o su sucursal está inactiva
     */
    @EntityGraph(attributePaths = {
            "empleado", "empleado.fotoPerfil",
            "sucursal", "sucursal.categoria", "sucursal.fotoPerfil",
            "sucursal.empleador"})
    @Query("SELECT s FROM SolicitudEmpleado s WHERE s.id = :id AND s.sucursal.activo = true")
    Optional<SolicitudEmpleado> findByIdConDetalle(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudEmpleado s WHERE s.id = :id AND s.sucursal.activo = true")
    Optional<SolicitudEmpleado> findActivaParaResolver(@Param("id") Integer id);


    /**
     * Indica si el usuario ya tiene una invitación pendiente de esa sucursal.
     * Resuelta una invitación (aprobada o rechazada), se permite enviar otra.
     *
     * @param empleadoId identificador del invitado
     * @param sucursalId identificador de la sucursal
     * @param estadoSolicitud estado a comprobar, normalmente PENDIENTE
     * @return {@code true} si existe una invitación con esa combinación y estado
     */
    boolean existsByEmpleadoIdAndSucursalIdAndEstado(Integer empleadoId, Integer sucursalId,
                                                     EstadoSolicitud estadoSolicitud);

}
