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

/**
 * Acceso a turnos: proyecciones de listado, consultas de disponibilidad,
 * actualizaciones condicionales de estado y agregaciones para estadísticas.
 *
 * <p>Las consultas que construyen un DTO evitan cargar la entidad completa; las que
 * devuelven {@code Turno} declaran un {@code EntityGraph} con las relaciones que el
 * llamador necesita. Los rangos de fecha son semiabiertos {@code [desde, hasta)}
 * salvo indicación contraria.</p>
 */
public interface TurnoRepository extends JpaRepository<Turno, Integer> {

    /**
     * Fecha y estado de todos los turnos con inicio en el rango, ordenados por fecha,
     * para construir las series administrativas. El extremo exclusivo evita contar
     * dos veces un turno que cae justo en el límite entre periodos.
     *
     * @param desde inicio del rango (inclusive)
     * @param hasta fin del rango (exclusivo)
     * @return una fila [fechaHora, estado] por turno
     */
    @Query("""
            SELECT t.fechaHora, t.estado
            FROM Turno t
            WHERE t.fechaHora >= :desde AND t.fechaHora < :hasta
            ORDER BY t.fechaHora
            """)
    List<Object[]> findDatosEstadisticasGlobales(@Param("desde") LocalDateTime desde,
                                                @Param("hasta") LocalDateTime hasta);

    /**
     * Fecha, estado, id y nombre del servicio de los turnos de una sucursal dentro
     * del rango. La navegación {@code t.servicio.sucursal.id} filtra sin una join
     * explícita; el resultado alimenta por igual la serie de estados y la demanda
     * por servicio en las estadísticas de la sucursal.
     *
     * @param sucursalId sucursal cuyos turnos se cuentan
     * @param desde      inicio del rango (inclusive)
     * @param hasta      fin del rango (exclusivo)
     * @return una fila [fechaHora, estado, servicioId, nombreServicio] por turno
     */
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

    /**
     * Cambia el estado y la marca de cambio solo si el turno sigue en uno de los
     * estados esperados. Al evaluar la condición dentro de la propia UPDATE la
     * transición es atómica: un webhook repetido o una baja concurrente afecta
     * 0 filas en lugar de sobrescribir un estado ya cerrado.
     *
     * @param turnoId         turno a actualizar
     * @param estadosActuales estados desde los cuales se permite la transición
     * @param nuevoEstado     estado resultante
     * @return 1 si cambió el estado; 0 si el turno ya estaba en otro estado
     */
    @Modifying
    @Query("update Turno t set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP where t.id = :turnoId and t.estado in :estadosActuales")
    int actualizarEstadoSiEs(@Param("turnoId") Integer turnoId,
                             @Param("estadosActuales") Collection<EstadoTurno> estadosActuales,
                             @Param("nuevoEstado") EstadoTurno nuevoEstado);

    /**
     * Rechaza un turno pendiente vencido de forma atómica: vuelve a validar el estado
     * y el plazo en la misma sentencia. Así, una confirmación de pago ocurrida entre
     * la consulta y la actualización afecta 0 filas en lugar de sobrescribir el estado.
     * COALESCE usa la fecha de reserva para los turnos que nunca cambiaron de estado.
     *
     * @param turnoId      turno candidato
     * @param estadoActual estado que debe seguir teniendo (PENDIENTE)
     * @param nuevoEstado  estado a escribir (PAGO_RECHAZADO)
     * @param fechaLimite  marca máxima admitida para el rechazo, según el plazo del turno
     * @return 1 si el turno fue rechazado; 0 si cambió de estado o no venció
     */
    @Modifying
    @Query("""
            update Turno t
               set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP
             where t.id = :turnoId
               and t.estado = :estadoActual
               and COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite
            """)
    int rechazarPendienteVencidoSiEs(@Param("turnoId") Integer turnoId,
                                     @Param("estadoActual") EstadoTurno estadoActual,
                                     @Param("nuevoEstado") EstadoTurno nuevoEstado,
                                     @Param("fechaLimite") LocalDateTime fechaLimite);

    /**
     * Confirma un turno pendiente por pago presencial solo si sigue pendiente y su
     * plazo no venció. La condición se evalúa en la misma UPDATE para evitar carreras
     * con el vencimiento automático o con otro intento de confirmación.
     *
     * @param turnoId      turno a confirmar
     * @param estadoActual estado que debe seguir teniendo (PENDIENTE)
     * @param nuevoEstado  estado resultante (CONFIRMADO)
     * @param fechaLimite  marca a partir de la cual el turno se considera vencido
     * @return 1 si se confirmó; 0 si ya no estaba pendiente o ya venció
     */
    @Modifying
    @Query("""
            update Turno t
               set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP
             where t.id = :turnoId
               and t.estado = :estadoActual
               and COALESCE(t.fechaModificacionEstado, t.fechaReserva) > :fechaLimite
            """)
    int confirmarPendienteNoVencidoSiEs(@Param("turnoId") Integer turnoId,
                                        @Param("estadoActual") EstadoTurno estadoActual,
                                        @Param("nuevoEstado") EstadoTurno nuevoEstado,
                                        @Param("fechaLimite") LocalDateTime fechaLimite);

    /**
     * Selecciona como candidatos a vencimiento los turnos en el estado dado cuya
     * última marca de tiempo no supera el límite: se usa fechaModificacionEstado
     * cuando existe y fechaReserva en caso contrario. El EntityGraph precarga las
     * relaciones que la notificación posterior necesita para evitar cargas diferidas.
     *
     * @param estado      estado que deben tener los candidatos (PENDIENTE)
     * @param fechaLimite marca más reciente admitida como vencida
     * @return turnos candidatos, pendientes aún de la validación exacta del plazo
     */
    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador"})
    @Query("SELECT t FROM Turno t WHERE t.estado = :estado AND COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite")
    List<Turno> findPendientesVencidos(@Param("estado") EstadoTurno estado,
                                       @Param("fechaLimite") LocalDateTime fechaLimite);

    /**
     * Actualización masiva de todos los turnos en el estado indicado cuya última
     * marca no supera el límite. A diferencia de rechazarPendienteVencidoSiEs, no
     * comprueba pagos acreditados ni aplica un plazo distinto por turno; por eso
     * el vencimiento programado delega en la variante condicional por id.
     *
     * @param estadoActual estado de partida
     * @param nuevoEstado  estado resultante
     * @param fechaLimite  marca máxima admitida para la actualización
     * @return cantidad de turnos actualizados
     */
    @Modifying
    @Query("update Turno t set t.estado = :nuevoEstado, t.fechaModificacionEstado = CURRENT_TIMESTAMP where t.estado = :estadoActual and COALESCE(t.fechaModificacionEstado, t.fechaReserva) <= :fechaLimite")
    int cancelarTurnosPendientesVencidos(@Param("estadoActual") EstadoTurno estadoActual,
                                          @Param("nuevoEstado") EstadoTurno nuevoEstado,
                                          @Param("fechaLimite") LocalDateTime fechaLimite);

    /**
     * Inicio y duración de los turnos del empleado dentro del día, excluidos los
     * estados que liberan la agenda. BETWEEN incluye ambos extremos: el servicio
     * pasa la medianoche y LocalTime.MAX para cubrir la jornada completa. No hay
     * ORDER BY porque el resultado solo se usa para detectar solapes.
     *
     * @param empleado        empleado cuya agenda se consulta
     * @param inicioDia       primer instante del día (inclusive)
     * @param finDia          último instante del día (inclusive)
     * @param estadosExcluidos estados que no ocupan la agenda, como CANCELADO o PAGO_RECHAZADO
     * @return intervalos [inicio, inicio + duración] de los turnos que ocupan al empleado
     */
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

    /**
     * Turnos del cliente en estados que ocupan su agenda, sin filtro de fecha:
     * la separación mínima de 30 minutos se exige frente a cualquier reserva
     * vigente del cliente, no solo frente a la del día que se está reservando.
     *
     * @param clienteId cliente cuyos turnos bloquean
     * @param estados   estados que cuentan como ocupados (PENDIENTE y CONFIRMADO)
     * @return inicio y duración de los turnos bloqueantes del cliente
     */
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

    /**
     * Turnos de una sucursal en un estado, ordenados por fecha y luego por id
     * descendente para mostrar primero las reservas más recientes. El LEFT JOIN a
     * la reseña conserva los turnos sin reseña con puntuación null; Pageable acota
     * el resultado en la base a la primera página del listado simple.
     *
     * @param sucursalId  sucursal cuyo historial se consulta
     * @param estadoTurno estado exacto que deben tener los turnos
     * @param pageable    desplazamiento y tamaño aplicados en la consulta
     * @return resúmenes [id, nombreServicio, fechaTurno, estadoTurno, puntuacion]
     */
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

    /**
     * Versión paginada del historial de sucursal con el mismo filtro y orden.
     * El countQuery repite sucursal y estado pero omite la reseña: no aporta al
     * total y podría duplicar filas si la relación dejara de ser uno a uno.
     *
     * @param sucursalId  sucursal cuyo historial se consulta
     * @param estadoTurno estado exacto que deben tener los turnos
     * @param pageable    número de página y tamaño fijo de 10
     * @return página de resúmenes y total coherente con el filtro de estado
     */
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

    /**
     * Turnos del cliente, sin filtro de estado, ordenados por fecha y luego por id
     * descendente. El LEFT JOIN incorpora la puntuación de la reseña cuando existe;
     * Pageable acota la consulta a la primera página del listado simple.
     *
     * @param clienteEmail email del cliente propietario de los turnos
     * @param pageable     desplazamiento y tamaño aplicados en la consulta
     * @return resúmenes [id, nombreServicio, fechaTurno, estadoTurno, puntuacion]
     */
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

    /**
     * Versión paginada de los turnos del cliente. El predicado
     * {@code :estadoTurno IS NULL OR t.estado = :estadoTurno} permite un filtro
     * opcional en la misma consulta, sin ramificar el repositorio; el countQuery
     * aplica exactamente el mismo predicado para que el total coincida con la página.
     *
     * @param clienteEmail email del cliente propietario de los turnos
     * @param estadoTurno  estado a filtrar, o null para incluir todos
     * @param pageable     número de página y tamaño fijo de 10
     * @return página de resúmenes y total coherente con el filtro opcional
     */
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

    /**
     * Turnos asignados al empleado en una sucursal y estado concretos, ordenados
     * por fecha y luego por id descendente. El filtro por sucursal se resuelve a
     * través del servicio del turno; el LEFT JOIN a la reseña aporta la puntuación.
     *
     * @param empleadoEmail email del empleado asignado
     * @param sucursalId    sucursal del servicio reservado
     * @param estadoTurno   estado exacto que deben tener los turnos
     * @param pageable      desplazamiento y tamaño aplicados en la consulta
     * @return resúmenes [id, nombreServicio, fechaTurno, estadoTurno, puntuacion]
     */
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

    /**
     * Versión paginada de los turnos del empleado en la sucursal, con el mismo
     * filtro y orden. El countQuery replica empleado, sucursal y estado omitiendo
     * la reseña, que no influye en el total.
     *
     * @param empleadoEmail email del empleado asignado
     * @param sucursalId    sucursal del servicio reservado
     * @param estadoTurno   estado exacto que deben tener los turnos
     * @param pageable      número de página y tamaño fijo de 10
     * @return página de resúmenes y total coherente con los tres filtros
     */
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

    /**
     * Entidades de la agenda diaria del cliente en un estado, con inicio en el
     * rango [desde, hasta) y ordenadas por hora. Se devuelven entidades y no DTO
     * porque el servicio necesita fechaReserva y duración para descartar turnos
     * superpuestos antes de mapear la respuesta; el EntityGraph evita N+1 al
     * leer cliente, empleado y servicio.
     *
     * @param clienteEmail email del cliente
     * @param desde        medianoche del día consultado (inclusive)
     * @param hasta        medianoche del día siguiente (exclusivo)
     * @param estadoTurno  estado exacto a mostrar en la agenda
     * @return turnos del día, pendientes aún del filtro de superposición
     */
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

    /**
     * Días con al menos un turno del cliente en el estado y rango dados. DISTINCT
     * sobre CAST a LocalDate agrupa los varios turnos de una misma jornada en una
     * sola fecha; el rango es semiabierto para no solapar días consecutivos.
     *
     * @param clienteEmail email del cliente
     * @param desde        medianoche del primer día (inclusive)
     * @param hasta        medianoche posterior al último día (exclusivo)
     * @param estadoTurno  estado exacto que deben tener los turnos contados
     * @return fechas ordenadas de forma ascendente
     */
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

    /**
     * Entidades de la agenda diaria de un empleado en una sucursal, con inicio en
     * el rango [desde, hasta) y ordenadas por hora. Combina la asignación directa
     * del turno con la sucursal del servicio; el EntityGraph trae cliente, empleado
     * y servicio para el mapeo y el filtro de superposiciones.
     *
     * @param empleadoEmail email del empleado asignado
     * @param sucursalId    sucursal del servicio reservado
     * @param desde         medianoche del día consultado (inclusive)
     * @param hasta         medianoche del día siguiente (exclusivo)
     * @param estadoTurno   estado exacto a mostrar en la agenda
     * @return turnos del día, pendientes aún del filtro de superposición
     */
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

    /**
     * Días con al menos un turno del empleado en esa sucursal y estado, dentro del
     * rango. DISTINCT sobre la fecha evita repetir un día con varias reservas.
     *
     * @param empleadoEmail email del empleado asignado
     * @param sucursalId    sucursal del servicio reservado
     * @param desde         medianoche del primer día (inclusive)
     * @param hasta         medianoche posterior al último día (exclusivo)
     * @param estadoTurno   estado exacto que deben tener los turnos contados
     * @return fechas ordenadas de forma ascendente
     */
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

    /**
     * Entidades de todos los turnos de la sucursal en un estado y día, ordenadas
     * por hora y por empleado para que el cliente pueda disponerlas en columnas.
     * El EntityGraph precarga cliente, empleado y servicio, necesarios para el
     * posterior filtro de superposiciones por empleado.
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del día consultado (inclusive)
     * @param hasta       medianoche del día siguiente (exclusivo)
     * @param estadoTurno estado exacto a mostrar en la agenda
     * @return turnos del día, pendientes aún del filtro de superposición
     */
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

    /**
     * Días con al menos un turno de la sucursal en el estado y rango indicados;
     * DISTINCT sobre la fecha agrupa las reservas de cada jornada. Son fechas
     * según los turnos existentes: el servicio de agenda las cruza después con
     * empleados activos y sus días laborables para igualar lo que puede mostrarse.
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del primer día (inclusive)
     * @param hasta       medianoche posterior al último día (exclusivo)
     * @param estadoTurno estado exacto que deben tener los turnos contados
     * @return fechas ordenadas de forma ascendente
     */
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

    /**
     * Proyección liviana de los turnos de empleados actuales de la sucursal en un
     * rango y estado, con la fecha de inicio y el id del empleado. Evita cargar
     * entidades y relaciones: el servicio solo necesita ambos datos para resolver
     * los días habilitados del calendario.
     *
     * <p>La pertenencia y el estado de la cuenta se resuelven en la base con
     * {@code EXISTS}, de modo que el filtro no multiplica filas ni requiere una
     * consulta por turno.</p>
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del primer día (inclusive)
     * @param hasta       medianoche posterior al último día (exclusivo)
     * @param estadoTurno estado exacto que deben tener los turnos
     * @return pares {@code [fechaHora, empleadoId]} ordenados por fecha
     */
    @Query("""
            SELECT t.fechaHora, t.empleado.id
            FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
              AND t.empleado IS NOT NULL
              AND t.empleado.activo = true
              AND EXISTS (
                  SELECT 1 FROM Sucursal s JOIN s.empleados e
                  WHERE s.id = :sucursalId AND e.id = t.empleado.id
              )
            ORDER BY t.fechaHora ASC
            """)
    List<Object[]> findTurnosActualesParaDias(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    /**
     * Días con al menos un turno de un empleado que ya no pertenece de forma
     * vigente a la sucursal. La condición se resuelve con {@code NOT EXISTS}
     * sobre {@code sucursal_empleados}: cubre tanto la desvinculación como la
     * baja de la cuenta, y no depende de días laborables ni de servicios activos
     * porque se trata de historial.
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del primer día (inclusive)
     * @param hasta       medianoche posterior al último día (exclusivo)
     * @param estadoTurno estado exacto que deben tener los turnos
     * @return fechas ordenadas de forma ascendente
     */
    @Query("""
            SELECT DISTINCT CAST(t.fechaHora AS LocalDate)
            FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
              AND t.empleado IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM Sucursal s JOIN s.empleados e
                  WHERE s.id = :sucursalId
                    AND e.id = t.empleado.id
                    AND e.activo = true
              )
            ORDER BY CAST(t.fechaHora AS LocalDate) ASC
            """)
    List<java.time.LocalDate> findDiasConTurnoSucursalPasados(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    /**
     * Turnos del día de empleados actuales de la sucursal, con las relaciones que
     * la agenda necesita. La pertenencia vigente y la cuenta activa se filtran en
     * la base para no devolver turnos de personas que ya no ocupan una columna.
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del día consultado (inclusive)
     * @param hasta       medianoche del día siguiente (exclusivo)
     * @param estadoTurno estado exacto a mostrar en la agenda
     * @return turnos del día de empleados actuales, pendientes del filtro de superposición
     */
    @EntityGraph(attributePaths = {"cliente", "empleado", "servicio"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
              AND t.empleado IS NOT NULL
              AND t.empleado.activo = true
              AND EXISTS (
                  SELECT 1 FROM Sucursal s JOIN s.empleados e
                  WHERE s.id = :sucursalId AND e.id = t.empleado.id
              )
            ORDER BY t.fechaHora ASC, t.empleado.id ASC
            """)
    List<Turno> findAgendaSucursalPorDiaActuales(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    /**
     * Turnos del día de empleados que ya no pertenecen de forma vigente a la
     * sucursal, con cliente, empleado y servicio precargados. La persona sigue
     * existiendo como usuario aunque esté inactiva, por lo que el detalle y la
     * columna histórica se pueden construir sin consultas adicionales.
     *
     * @param sucursalId  sucursal del servicio reservado
     * @param desde       medianoche del día consultado (inclusive)
     * @param hasta       medianoche del día siguiente (exclusivo)
     * @param estadoTurno estado exacto a mostrar en la agenda
     * @return turnos del día de empleados pasados, pendientes del filtro de superposición
     */
    @EntityGraph(attributePaths = {"cliente", "empleado", "servicio"})
    @Query("""
            SELECT t FROM Turno t
            WHERE t.servicio.sucursal.id = :sucursalId
              AND t.fechaHora >= :desde AND t.fechaHora < :hasta
              AND t.estado = :estadoTurno
              AND t.empleado IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM Sucursal s JOIN s.empleados e
                  WHERE s.id = :sucursalId
                    AND e.id = t.empleado.id
                    AND e.activo = true
              )
            ORDER BY t.fechaHora ASC, t.empleado.id ASC
            """)
    List<Turno> findAgendaSucursalPorDiaPasados(
            @Param("sucursalId") Integer sucursalId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estadoTurno") EstadoTurno estadoTurno);

    /**
     * Turno con todas las relaciones que el detalle necesita, incluidas la foto
     * del empleado, el empleador de la sucursal y la reseña. El EntityGraph evita
     * cargas diferidas al construir el DTO fuera de la consulta.
     *
     * @param id identificador del turno
     * @return el turno con sus detalles, o empty si no existe
     */
    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.id = :id")
    Optional<Turno> findByIdConDetalles(@Param("id") Integer id);

    /**
     * Solo el estado del turno, sin cargar entidades, para resolver webhooks y
     * saber si una transición condicional llegó a aplicarse.
     *
     * @param id identificador del turno
     * @return estado actual, o empty si el turno no existe
     */
    @Query("SELECT t.estado FROM Turno t WHERE t.id = :id")
    Optional<EstadoTurno> findEstadoById(@Param("id") Integer id);

    /**
     * Turnos del empleado en los estados que aún pueden cancelarse, sin filtro de
     * fecha ni de sucursal: la baja lógica del empleado alcanza toda su agenda.
     * El EntityGraph trae las relaciones que la notificación de cancelación lee.
     *
     * @param empleadoId empleado dado de baja
     * @param estados    estados cancelables (PENDIENTE y CONFIRMADO)
     * @return turnos candidatos a cancelación
     */
    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.empleado.id = :empleadoId AND t.estado IN :estados")
    List<Turno> findCancelablesPorEmpleado(
            @Param("empleadoId") Integer empleadoId,
            @Param("estados") Collection<EstadoTurno> estados);

    /**
     * Turnos cancelables de todos los empleados de una sucursal, cualquiera sea
     * la fecha. La sucursal se obtiene navegando desde el servicio del turno.
     *
     * @param sucursalId sucursal dada de baja
     * @param estados    estados cancelables (PENDIENTE y CONFIRMADO)
     * @return turnos candidatos a cancelación
     */
    @EntityGraph(attributePaths = {
            "cliente", "empleado", "empleado.fotoPerfil",
            "servicio", "servicio.sucursal", "servicio.sucursal.empleador",
            "resenia"})
    @Query("SELECT t FROM Turno t WHERE t.servicio.sucursal.id = :sucursalId AND t.estado IN :estados")
    List<Turno> findCancelablesPorSucursal(
            @Param("sucursalId") Integer sucursalId,
            @Param("estados") Collection<EstadoTurno> estados);

    /**
     * Turnos cancelables de la sucursal cuyo inicio cae en la fecha cerrada; el
     * rango [desde, hasta) cubre la jornada completa sin incluir el día siguiente.
     *
     * @param sucursalId sucursal afectada por el cierre
     * @param desde      medianoche de la fecha cerrada (inclusive)
     * @param hasta      medianoche del día siguiente (exclusivo)
     * @param estados    estados cancelables (PENDIENTE y CONFIRMADO)
     * @return turnos de esa jornada candidatos a cancelación
     */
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

    /**
     * Turnos cancelables donde coinciden el empleado y la sucursal: representa
     * la relación de trabajo que se desvincula, sin afectar sus turnos en otras
     * sucursales. La sucursal se deriva del servicio reservado.
     *
     * @param empleadoId empleado desvinculado
     * @param sucursalId sucursal de la que se desvincula
     * @param estados    estados cancelables (PENDIENTE y CONFIRMADO)
     * @return turnos de esa relación candidatos a cancelación
     */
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

    /**
     * Cuenta los turnos recientes de cada sucursal activa para el ranking de
     * "más demandadas". La join a servicio permite agrupar por su sucursal;
     * EXISTS exige al menos un servicio activo con un empleado habilitado activo
     * y evita repetir turnos por cada habilitación. El orden por COUNT descendente
     * y luego por id ascendente desempata; Pageable toma solo el top.
     *
     * @param estados estados que se contabilizan (CONFIRMADO y REALIZADO)
     * @param desde   fecha mínima del turno, sin límite superior
     * @param pageable cantidad de sucursales a devolver
     * @return filas [sucursalId, cantidad] ordenadas por demanda
     */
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

    /**
     * Puntúa las categorías que el cliente reservó en los últimos 180 días con
     * pesos decrecientes según antigüedad: 1.0 para turnos desde hace30, 0.7 desde
     * hace90 y 0.4 en el resto. GROUP BY colapsa los turnos de una misma categoría
     * y ORDER BY repite la expresión para jerarquizar preferencias recientes; la
     * suma se usa solo para ordenar, no como valor mostrado al usuario.
     *
     * @param email   email del cliente cuyas reservas se ponderan
     * @param estados estados que se contabilizan (CONFIRMADO y REALIZADO)
     * @param hace30  instante a partir del cual el turno pesa 1.0
     * @param hace90  instante a partir del cual pesa 0.7; antes pesa 0.4
     * @param hace180 límite inferior de la ventana consultada
     * @return filas [categoría, sumaPonderada] ordenadas por peso y categoría
     */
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

    /**
     * Ids de sucursales que el cliente ya reservó en estados contabilizados, sin
     * límite de fecha. DISTINCT evita repetir una sucursal con varios turnos; el
     * resultado se usa para no recomendar al cliente negocios ya conocidos.
     *
     * @param email   email del cliente
     * @param estados estados que cuentan como reserva efectiva (CONFIRMADO y REALIZADO)
     * @return sucursales ya reservadas por el cliente
     */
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
