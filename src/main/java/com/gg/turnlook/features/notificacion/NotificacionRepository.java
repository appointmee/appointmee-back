package com.gg.turnlook.features.notificacion;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Consultas de notificaciones siempre acotadas al usuario.
 *
 * <p>No existe un método de listado global: el email del autenticado es parte
 * obligatoria de cada consulta, de modo que una cuenta no pueda acceder a las
 * notificaciones de otra.</p>
 */
public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    /**
     * Listado paginado del usuario sin filtro de tipo.
     * Se conserva para los llamadores que no conocen el filtro nuevo.
     *
     * @param email email del usuario autenticado
     * @param leida filtro de lectura; {@code null} no filtra
     * @param pageable página y tamaño solicitados
     * @return notificaciones propias que pasan el filtro
     */
    default Page<Notificacion> listarPorUsuario(String email, Boolean leida, Pageable pageable) {
        return listarPorUsuario(email, null, leida, pageable);
    }

    /**
     * Listado paginado del usuario. {@code tipo} y {@code leida} nulos significan
     * "sin filtro"; combinar ambos no descarta resultados de la otra dimensión.
     * El orden se fija aquí para que la paginación sea estable: primero por fecha
     * descendente (las más nuevas primero) y, si empatan, por id descendente.
     *
     * @param email email del usuario autenticado, restricción obligatoria de la consulta
     * @param tipo categoría a filtrar; {@code null} no filtra
     * @param leida estado de lectura a filtrar; {@code null} no filtra
     * @param pageable página y tamaño solicitados
     * @return página de notificaciones propias ordenadas por fecha e id
     */
    @Query("""
            select n
            from Notificacion n
            where n.usuario.email = :email
              and (:tipo is null or n.tipo = :tipo)
              and (:leida is null or n.leida = :leida)
            order by n.fechaCreacion desc, n.id desc
            """)
    Page<Notificacion> listarPorUsuario(@Param("email") String email,
                                        @Param("tipo") TipoNotificacion tipo,
                                        @Param("leida") Boolean leida,
                                        Pageable pageable);

    /**
     * Una notificación sólo es visible para su dueño. El email del autenticado forma
     * parte del filtro para que un id ajeno se reporte como no encontrado.
     *
     * @param id identificador de la notificación
     * @param email email del usuario autenticado
     * @return la notificación si pertenece al usuario; vacío en caso contrario
     */
    Optional<Notificacion> findByIdAndUsuarioEmail(Integer id, String email);

    /**
     * Contador de no leídas calculado en la base de datos: filtra por dueño y por
     * estado de lectura, sin traer entidades a memoria.
     *
     * @param email email del usuario autenticado
     * @return cantidad de notificaciones propias con {@code leida = false}
     */
    @Query("""
            select count(n)
            from Notificacion n
            where n.usuario.email = :email and n.leida = false
            """)
    long contarNoLeidas(@Param("email") String email);

    /**
     * Marca como leídas todas las no leídas del usuario, opcionalmente de un tipo.
     * La restricción por email evita alterar notificaciones de otras cuentas y la
     * condición sobre {@code leida} hace idempotente la actualización en bloque.
     *
     * @param email email del usuario autenticado
     * @param tipo categoría a marcar; {@code null} incluye todas
     * @return cantidad de notificaciones actualizadas
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notificacion n set n.leida = true
            where n.usuario.email = :email
              and n.leida = false
              and (:tipo is null or n.tipo = :tipo)
            """)
    int marcarTodasLeidas(@Param("email") String email, @Param("tipo") TipoNotificacion tipo);

    /**
     * Marca como leídas las notificaciones de mensajes de una conversación concreta.
     * Al abrir el hilo, el contador del centro de notificaciones queda sincronizado
     * con la marca de lectura del chat. La restricción por email evita alterar avisos
     * de otra cuenta y la condición de lectura hace idempotente la actualización.
     *
     * @param email email del usuario autenticado
     * @param tipo categoría de la notificación, MENSAJE
     * @param destinoTipo tipo de destino, CONVERSACION
     * @param destinoId id de la conversación abierta
     * @return cantidad de notificaciones actualizadas
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notificacion n set n.leida = true
            where n.usuario.email = :email
              and n.leida = false
              and n.tipo = :tipo
              and n.destinoTipo = :destinoTipo
              and n.destinoId = :destinoId
            """)
    int marcarLeidasDeConversacion(@Param("email") String email,
                                   @Param("tipo") TipoNotificacion tipo,
                                   @Param("destinoTipo") TipoDestinoNotificacion destinoTipo,
                                   @Param("destinoId") Integer destinoId);
}
