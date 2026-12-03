package com.gg.turnlook.features.resenia;

import com.gg.turnlook.features.resenia.dto.ReseniaResponseDTO;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;







/** Consultas de reseñas y agregados de puntuación por sucursal, servicio y empleado. */
public interface ReseniaRepository extends JpaRepository<Resenia, Integer> {

    /**
     * Unica consulta de resenias por sucursal: OFFSET/LIMIT, total y orden se
     * resuelven en la base. El id como desempate mantiene el orden estable
     * cuando varias resenias comparten fecha. La vista previa reutiliza esta
     * misma consulta con page 0 y tamano 5; el historial usa paginas de 10.
     * El nombre del empleado sale del snapshot de la resenia, nunca de la
     * relacion con Usuario. La vigencia se consulta por el id guardado en el
     * snapshot: asi no depende de que el turno conserve su relacion con el
     * empleado (sin fila activa, o sin pertenencia a esta sucursal, se aclara).
     */
    @Query(value = """
                SELECT new com.gg.turnlook.features.resenia.dto.ReseniaResponseDTO(
                    r.puntuacion, r.comentario, r.fechaResenia,
                    r.empleadoNombre, r.empleadoApellido,
                    CASE
                        WHEN r.empleadoId IS NULL OR r.empleadoNombre IS NULL THEN false
                        WHEN e.id IS NULL OR e.activo = false OR suc.id IS NULL THEN false
                        ELSE true
                    END)
                FROM Resenia r
                LEFT JOIN Usuario e ON e.id = r.empleadoId
                LEFT JOIN e.sucursalesEmpleado suc WITH suc.id = :sucursalId
                WHERE r.turno.servicio.sucursal.id = :sucursalId
                ORDER BY r.fechaResenia DESC, r.id DESC
            """,
            countQuery = """
                SELECT COUNT(r) FROM Resenia r
                WHERE r.turno.servicio.sucursal.id = :sucursalId
            """)
    Page<ReseniaResponseDTO> findPageReseniasPorSucursal(
            @Param("sucursalId") Integer sucursalId,
            Pageable pageable);


    /**
     * @param sucursalId sucursal a consultar
     * @return promedio de todas sus reseñas, o null si no tiene
     */
    @Query("""
                SELECT AVG(r.puntuacion)
                FROM Resenia r
                WHERE r.turno.servicio.sucursal.id = :sucursalId
            """)
    Double promedioPuntuacionesSucursal(Integer sucursalId);


    /**
     * @param servicioId servicio a consultar
     * @return promedio de sus reseñas, o null si no tiene
     */
    @Query("""
                SELECT AVG(r.puntuacion)
                FROM Resenia r
                WHERE r.turno.servicio.id = :servicioId
            """)
    Double promedioPuntuacionesServicio(Integer servicioId);


    /**
     * @param empleadoId empleado a consultar
     * @param sucursalId sucursal en la que deben haberse atendido los turnos
     * @return promedio del empleado en esa sucursal, o null si no tiene reseñas
     */
    @Query("""
                SELECT AVG(r.puntuacion)
                FROM Resenia r
                WHERE r.turno.empleado.id = :empleadoId
                    AND r.turno.servicio.sucursal.id = :sucursalId
            """)
    Double promedioPuntuacionesEmpleado(
            @Param("empleadoId") Integer empleadoId,
            @Param("sucursalId") Integer sucursalId);


    /**
     * @param sucursalId sucursal a consultar
     * @return cantidad de reseñas recibidas
     */
    @Query("""
                SELECT COUNT(r)
                FROM Resenia r
                WHERE r.turno.servicio.sucursal.id = :sucursalId
            """)
    Long puntuacionesTotalesSucursal(Integer sucursalId);


    /**
     * @param servicioId servicio a consultar
     * @return cantidad de reseñas recibidas
     */
    @Query("""
                SELECT COUNT(r)
                FROM Resenia r
                WHERE r.turno.servicio.id = :servicioId
            """)
    Long puntuacionesTotalesServicio(Integer servicioId);


    /**
     * @param empleadoId empleado a consultar
     * @param sucursalId sucursal en la que deben haberse atendido los turnos
     * @return cantidad de reseñas del empleado en esa sucursal
     */
    @Query("""
                SELECT COUNT(r)
                FROM Resenia r
                WHERE r.turno.empleado.id = :empleadoId
                    AND r.turno.servicio.sucursal.id = :sucursalId
            """)
    Long puntuacionesTotalesEmpleado(
            @Param("empleadoId") Integer empleadoId,
            @Param("sucursalId") Integer sucursalId);


    /**
     * Resumen de varias sucursales en una sola consulta, para evitar el N+1 en
     * las listas. El join llega hasta sucursal (no se queda en servicio) para
     * que el id devuelto sea el de la sucursal.
     *
     * @param sucursalIds sucursales a incluir
     * @return filas [sucursalId, promedio, cantidad], una por sucursal con reseñas
     */
    @Query("""
                SELECT s.id, AVG(r.puntuacion), COUNT(r.id)
                FROM Resenia r
                JOIN r.turno.servicio.sucursal s
                WHERE s.id IN :sucursalIds
                GROUP BY s.id
            """)
    List<Object[]> resumenPuntuacionesPorSucursal(@Param("sucursalIds") List<Integer> sucursalIds);


    /**
     * Resumen de varios servicios en una sola consulta.
     *
     * @param servicioIds servicios a incluir
     * @return filas [servicioId, promedio, cantidad], una por servicio con reseñas
     */
    @Query("""
                SELECT t.servicio.id, AVG(r.puntuacion), COUNT(r.id)
                FROM Resenia r
                JOIN r.turno t
                WHERE t.servicio.id IN :servicioIds
                GROUP BY t.servicio.id
            """)
    List<Object[]> resumenPuntuacionesPorServicio(@Param("servicioIds") List<Integer> servicioIds);


    /**
     * Resumen de varios empleados en una sola consulta, contando únicamente
     * los turnos atendidos en la sucursal indicada.
     *
     * @param empleadoIds empleados a incluir
     * @param sucursalId sucursal a la que se restringen los turnos
     * @return filas [empleadoId, promedio, cantidad]
     */
    @Query("""
                SELECT t.empleado.id, AVG(r.puntuacion), COUNT(r.id)
                FROM Resenia r
                JOIN r.turno t
                WHERE t.empleado.id IN :empleadoIds
                    AND t.servicio.sucursal.id = :sucursalId
                GROUP BY t.empleado.id
            """)
    List<Object[]> resumenPuntuacionesPorEmpleado(
            @Param("empleadoIds") List<Integer> empleadoIds,
            @Param("sucursalId") Integer sucursalId);



}



