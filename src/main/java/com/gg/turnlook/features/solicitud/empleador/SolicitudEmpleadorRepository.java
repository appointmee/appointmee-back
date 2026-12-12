package com.gg.turnlook.features.solicitud.empleador;

import com.gg.turnlook.features.solicitud.EstadoSolicitud;
import com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;




/**
 * Acceso a las solicitudes de empleador. Los resúmenes se proyectan
 * directamente en DTO (sin cargar entidades ni colecciones) y el detalle
 * resuelve usuario y ubicaciones con JOIN FETCH para evitar consultas N+1.
 */
public interface SolicitudEmpleadorRepository extends JpaRepository<SolicitudEmpleador, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SolicitudEmpleador s where s.id = :id")
    Optional<SolicitudEmpleador> findParaResolver(@Param("id") Integer id);

    /**
     * Indica si el usuario tiene solicitudes en el estado indicado.
     * Se usa para bloquear un nuevo envío mientras existe una pendiente.
     *
     * @param userId identificador del solicitante
     * @param estado estado a buscar
     * @return {@code true} si existe al menos una solicitud con ese estado
     */
    boolean existsByUsuarioIdAndEstado(Integer userId, EstadoSolicitud estado);


    /**
     * Resumen paginado para administración, con filtro opcional por estado.
     * Con {@code :estado IS NULL} se devuelven todos los estados, incluidos los
     * históricos; con un valor, la comparación se resuelve en la consulta.
     * El {@code countQuery} repite el filtro para que los metadatos coincidan
     * con el contenido, y el id desempata la fecha para paginar de forma estable.
     * La navegación {@code s.usuario...} se traduce a un join implícito, sin
     * traer la entidad Usuario completa.
     *
     * @param estado filtro opcional; {@code null} significa sin filtro
     * @param pageable página y tamaño aplicados por Spring Data (OFFSET/LIMIT)
     * @return página de resúmenes, ordenada por fecha y id descendentes
     */
    @Query(value = """
                SELECT new com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO(
                    s.id, s.usuario.nombre, s.usuario.apellido, s.fechaSolicitud, s.estado)
                FROM SolicitudEmpleador s
                WHERE :estado IS NULL OR s.estado = :estado
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """,
            countQuery = """
                SELECT COUNT(s)
                FROM SolicitudEmpleador s
                WHERE :estado IS NULL OR s.estado = :estado
            """)
    Page<SolicitudEmpleadorMiniDTO> findMiniAdmin(
            @Param("estado") EstadoSolicitud estado,
            Pageable pageable);


    /**
     * Resúmenes de las solicitudes de un usuario con {@code Pageable} aplicado
     * solo al contenido, sin metadatos de página. Actualmente no es usada por
     * los servicios: el listado propio emplea {@code findPageByUsuarioEmail}.
     *
     * @param userEmail email del solicitante
     * @param pageable desplazamiento y límite de la consulta
     * @return resúmenes ordenados por fecha y id descendentes
     */
    @Query("""
                SELECT new com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO(
                    s.id, s.usuario.nombre, s.usuario.apellido, s.fechaSolicitud, s.estado)
                FROM SolicitudEmpleador s
                WHERE s.usuario.email = :userEmail
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """)
    List<SolicitudEmpleadorMiniDTO> findMiniByUsuarioEmail(
            @Param("userEmail") String userEmail,
            Pageable pageable);

    /**
     * Listado propio paginado: filtra por email del solicitante y ordena por
     * fecha y id descendentes. El {@code countQuery} usa el mismo filtro para
     * que el total de elementos sea el de las solicitudes del usuario.
     *
     * @param userEmail email del solicitante autenticado
     * @param pageable página y tamaño aplicados por Spring Data
     * @return página de resúmenes del usuario
     */
    @Query(value = """
                SELECT new com.gg.turnlook.features.solicitud.empleador.dto.SolicitudEmpleadorMiniDTO(
                    s.id, s.usuario.nombre, s.usuario.apellido, s.fechaSolicitud, s.estado)
                FROM SolicitudEmpleador s
                WHERE s.usuario.email = :userEmail
                ORDER BY s.fechaSolicitud DESC, s.id DESC
            """,
            countQuery = """
                SELECT COUNT(s) FROM SolicitudEmpleador s
                WHERE s.usuario.email = :userEmail
            """)
    Page<SolicitudEmpleadorMiniDTO> findPageByUsuarioEmail(
            @Param("userEmail") String userEmail,
            Pageable pageable);


    /**
     * Detalle en una sola consulta. LEFT JOIN FETCH carga al usuario y todas
     * las ubicaciones sin una consulta por ubicación; {@code DISTINCT} evita
     * repetir la solicitud por cada fila de la colección.
     *
     * @param solicitudId identificador de la solicitud
     * @return la solicitud con sus relaciones, o vacío si no existe
     */
    @Query("""
                SELECT DISTINCT s FROM SolicitudEmpleador s
                LEFT JOIN FETCH s.usuario
                LEFT JOIN FETCH s.ubicaciones
                WHERE s.id = :solicitudId
            """)
    Optional<SolicitudEmpleador> findByIdConUbicaciones(
            @Param("solicitudId") Integer solicitudId);


}
