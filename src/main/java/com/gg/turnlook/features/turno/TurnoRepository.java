package com.gg.turnlook.features.turno;

import com.gg.turnlook.features.turno.dto.TurnoDisponibilidadDTO;
import com.gg.turnlook.features.turno.dto.TurnoMiniDTO;
import com.gg.turnlook.features.usuario.Usuario;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TurnoRepository extends JpaRepository<Turno, Integer> {

    @Query("""
            SELECT t.fechaHora, t.estado
            FROM Turno t
            WHERE t.fechaHora >= :desde AND t.fechaHora < :hasta
            ORDER BY t.fechaHora
            """)
    List<Object[]> findDatosEstadisticasGlobales(@Param("desde") LocalDateTime desde,
                                                @Param("hasta") LocalDateTime hasta);

    @Query("""
            SELECT t.fechaHora, t.estado, t.servicio.id, t.servicio.nombre
            FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
            ORDER BY t.fechaHora
            """)
    List<Object[]> findDatosEstadisticas(@Param("sucursalId") Integer sucursalId,
                                         @Param("desde") LocalDateTime desde,
                                         @Param("hasta") LocalDateTime hasta);

    @Modifying
    @Query("update Turno t set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP where t.id = :turnoId and t.estado in :estadosActuales")
    int actualizarEstadoSiEs(@Param("turnoId") Integer turnoId,
                             @Param("estadosActuales") Collection<EstadoTurno> estadosActuales,
                             @Param("nuevoEstado") EstadoTurno nuevoEstado);

    /**
     * Rechaza un turno pendiente vencido de forma atómica: vuelve a validar el estado,
     * el plazo y que no exista un pago acreditado en la misma sentencia. Así, un pago
     * confirmado entre la consulta y la actualización no puede ser rechazado.
     */
    @Modifying
    @Query("""
            update Turno t
               set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP
             where t.id = :turnoId
               and t.estado = :estadoActual
               and COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite
               and not exists (
                       select p.id from Pago p
                        where p.turno.id = t.id and p.paymentState = :estadoPagoAcreditado)
            """)
    int rechazarPendienteVencidoSiEs(@Param("turnoId") Integer turnoId,
                                     @Param("estadoActual") EstadoTurno estadoActual,
                                     @Param("nuevoEstado") EstadoTurno nuevoEstado,
                                     @Param("fechaLimite") LocalDateTime fechaLimite,
                                     @Param("estadoPagoAcreditado") com.gg.turnlook.features.payment.PaymentState estadoPagoAcreditado);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador"})
    @Query("SELECT t FROM Turno t WHERE t.estado = :estado AND COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite")
    List<Turno> findPendientesVencidos(@Param("estado") EstadoTurno estado,
                                       @Param("fechaLimite") LocalDateTime fechaLimite);

    @Modifying
    @Query("update Turno t set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP where t.estado = :estadoActual and COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite")
    int cancelarTurnosPendientesVencidos(@Param("estadoActual") EstadoTurno estadoActual,
                                          @Param("nuevoEstado") EstadoTurno nuevoEstado,
                                          @Param("fechaLimite") LocalDateTime fechaLimite);

    @Query("""
                SELECT new com.gg.turnlook.features.turno.dto.TurnoDisponibilidadDTO(
                    t.fechaHora, t.servicio.duracion)
                FROM Turno t
                WHERE t.empleado = :empleado
                    AND t.fechaHora BETWEEN :inicioDia AND :finDia
                    AND t.estado NOT IN :estadosExcluidos
            """)
    List<TurnoDisponibilidadDTO> findDisponibilidadPorEmpleado(
            @Param("empleado") Usuario empleado,
            @Param("inicioDia") LocalDateTime inicioDia,
            @Param("finDia") LocalDateTime finDia,
            @Param("estadosExcluidos") Collection<EstadoTurno> estadosExcluidos);

    @Query("""
                SELECT new com.gg.turnlook.features.turno.dto.TurnoDisponibilidadDTO(
                    t.fechaHora, t.servicio.duracion)
                FROM Turno t
                WHERE t.cliente.id = :clienteId
                    AND t.estado IN :estados
            """)
    List<TurnoDisponibilidadDTO> findBloqueantesPorCliente(
            @Param("clienteId") Integer clienteId,
            @Param("estados") Collection<EstadoTurno> estados);

    @Query("""
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
                ORDER BY t.fechaHora DESC, t.id DESC
            """)
    List<TurnoMiniDTO> findMiniByServicioSucursalIdAndEstado(
            @Param("sucursalId") Integer sucursalId,
            @Param("estadoTurno") EstadoTurno estadoTurno,
            Pageable pageable);

    @Query(value = """
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
                ORDER BY t.fechaHora DESC, t.id DESC
            """,
            countQuery = """
                SELECT COUNT(t) FROM Turno t
                WHERE t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
            """)
    Page<TurnoMiniDTO> findPageByServicioSucursalIdAndEstado(
            @Param("sucursalId") Integer sucursalId,
            @Param("estadoTurno") EstadoTurno estadoTurno,
            Pageable pageable);

    @Query("""
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.cliente.email = :clienteEmail
                ORDER BY t.fechaHora DESC, t.id DESC
            """)
    List<TurnoMiniDTO> findMiniByClienteEmail(
            @Param("clienteEmail") String clienteEmail,
            Pageable pageable);

    @Query(value = """
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.cliente.email = :clienteEmail
                    AND (:estadoTurno IS NULL OR t.estado = :estadoTurno)
                ORDER BY t.fechaHora DESC, t.id DESC
            """,
            countQuery = """
                SELECT COUNT(t) FROM Turno t
                WHERE t.cliente.email = :clienteEmail
                    AND (:estadoTurno IS NULL OR t.estado = :estadoTurno)
            """)
    Page<TurnoMiniDTO> findPageByClienteEmail(
            @Param("clienteEmail") String clienteEmail,
            @Param("estadoTurno") EstadoTurno estadoTurno,
            Pageable pageable);

    @Query("""
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.empleado.email = :empleadoEmail
                    AND t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
                ORDER BY t.fechaHora DESC, t.id DESC
            """)
    List<TurnoMiniDTO> findMiniByEmpleadoEmailAndServicioSucursalIdAndEstado(
            @Param("empleadoEmail") String empleadoEmail,
            @Param("sucursalId") Integer sucursalId,
            @Param("estadoTurno") EstadoTurno estadoTurno,
            Pageable pageable);

    @Query(value = """
                SELECT new com.gg.turnlook.features.turno.dto.TurnoMiniDTO(
                    t.id, t.servicio.nombre, t.fechaHora, t.estado, r.puntuacion)
                FROM Turno t
                LEFT JOIN t.resenia r
                WHERE t.empleado.email = :empleadoEmail
                    AND t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
                ORDER BY t.fechaHora DESC, t.id DESC
            """,
            countQuery = """
                SELECT COUNT(t) FROM Turno t
                WHERE t.empleado.email = :empleadoEmail
                    AND t.servicio.sucursal.id = :sucursalId
                    AND t.estado = :estadoTurno
            """)
    Page<TurnoMiniDTO> findPageByEmpleadoEmailAndServicioSucursalIdAndEstado(
            @Param("empleadoEmail") String empleadoEmail,
            @Param("sucursalId") Integer sucursalId,
            @Param("estadoTurno") EstadoTurno estadoTurno,
            Pageable pageable);

    // Agenda por día (cliente). Se devuelven entidades para filtrar por fechaReserva en el servicio.
    @EntityGraph(attributePaths = {"cliente", "empleado", "servicio"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.cliente.email = :clienteEmail
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY t.fechaHora ASC
            """)
    List<Turno> findAgendaClientePorDia(
            @Param("clienteEmail") String clienteEmail,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    @Query("""
            SELECT DISTINCT CAST(t.fechaHora AS LocalDate)
            FROM Turno t
            WHERE t.cliente.email = :clienteEmail
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY CAST(t.fechaHora AS LocalDate) ASC
            """)
    List<java.time.LocalDate> findDiasConTurnoCliente(
            @Param("clienteEmail") String clienteEmail,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    // Agenda por día (empleado en sucursal).
    @EntityGraph(attributePaths = {"cliente", "empleado", "servicio"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.empleado.email = :empleadoEmail
              AND t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY t.fechaHora ASC
            """)
    List<Turno> findAgendaEmpleadoSucursalPorDia(
            @Param("empleadoEmail") String empleadoEmail,
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    @Query("""
            SELECT DISTINCT CAST(t.fechaHora AS LocalDate)
            FROM Turno t
            WHERE t.empleado.email = :empleadoEmail
              AND t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY CAST(t.fechaHora AS LocalDate) ASC
            """)
    List<java.time.LocalDate> findDiasConTurnoEmpleadoSucursal(
            @Param("empleadoEmail") String empleadoEmail,
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    // Agenda por día (sucursal - empleador).
    @EntityGraph(attributePaths = {"cliente", "empleado", "servicio"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY t.fechaHora ASC, t.empleado.id ASC
            """)
    List<Turno> findAgendaSucursalPorDia(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    @Query("""
            SELECT DISTINCT CAST(t.fechaHora AS LocalDate)
            FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
            ORDER BY CAST(t.fechaHora AS LocalDate) ASC
            """)
    List<java.time.LocalDate> findDiasConTurnoSucursal(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.id = :id")
    Optional<Turno> findByIdConDetalles(@Param("id") Integer id);

    @Query("SELECT t.estado FROM Turno t WHERE t.id = :id")
    Optional<EstadoTurno> findEstadoById(@Param("id") Integer id);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.empleado.id = :empleadoId AND t.estado IN :estados")
    List<Turno> findCancelablesPorEmpleado(
            @Param("empleadoId") Integer empleadoId,
            @Param("estados") Collection<EstadoTurno> estados);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.servicio.sucursal.id = :sucursalId AND t.estado IN :estados")
    List<Turno> findCancelablesPorSucursal(
            @Param("sucursalId") Integer sucursalId,
            @Param("estados") Collection<EstadoTurno> estados);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde
              AND t.fechaHora < :hasta
              AND t.estado IN :estados
            """)
    List<Turno> findCancelablesPorSucursalYFecha(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estados") Collection<EstadoTurno> estados);

    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.empleado.id = :empleadoId
                AND t.servicio.sucursal.id = :sucursalId
                AND t.estado IN :estados
            """)
    List<Turno> findCancelablesPorEmpleadoYSucursal(
            @Param("empleadoId") Integer empleadoId,
            @Param("sucursalId") Integer sucursalId,
            @Param("estados") Collection<EstadoTurno> estados);

    @Query("""
            SELECT sv.sucursal.id, COUNT(t)
            FROM Turno t JOIN t.servicio sv
            WHERE t.estado IN :estados
              AND t.fechaHora >= :desde
              AND sv.sucursal.activo = true
              AND EXISTS (
                  SELECT 1 FROM Servicio s2
                  JOIN s2.empleadosHabilitados eh
                  WHERE s2.sucursal = sv.sucursal AND s2.activo = true AND eh.activo = true
              )
            GROUP BY sv.sucursal.id
            ORDER BY COUNT(t) DESC, sv.sucursal.id ASC
            """)
    List<Object[]> contarTurnosRecientesPorSucursal(
            @Param("estados") Collection<EstadoTurno> estados,
            @Param("desde") LocalDateTime desde,
            Pageable pageable);

    @Query("""
            SELECT t.servicio.sucursal.categoria.categoria,
                   SUM(CASE
                       WHEN t.fechaHora >= :hace30 THEN 1.0
                       WHEN t.fechaHora >= :hace90 THEN 0.7
                       ELSE 0.4 END)
            FROM Turno t
            WHERE t.cliente.email = :email
              AND t.estado IN :estados
              AND t.fechaHora >= :hace180
            GROUP BY t.servicio.sucursal.categoria.categoria
            ORDER BY SUM(CASE
                       WHEN t.fechaHora >= :hace30 THEN 1.0
                       WHEN t.fechaHora >= :hace90 THEN 0.7
                       ELSE 0.4 END) DESC,
                     t.servicio.sucursal.categoria.categoria ASC
            """)
    List<Object[]> puntuarCategoriasPorCliente(
            @Param("email") String email,
            @Param("estados") Collection<EstadoTurno> estados,
            @Param("hace30") LocalDateTime hace30,
            @Param("hace90") LocalDateTime hace90,
            @Param("hace180") LocalDateTime hace180);

    @Query("""
            SELECT DISTINCT t.servicio.sucursal.id
            FROM Turno t
            WHERE t.cliente.email = :email
              AND t.estado IN :estados
            """)
    List<Integer> findSucursalesYaReservadasPorCliente(
            @Param("email") String email,
            @Param("estados") Collection<EstadoTurno> estados);
}
