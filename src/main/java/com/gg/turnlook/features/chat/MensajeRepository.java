package com.gg.turnlook.features.chat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Historial, idempotencia, estados de entrega y contadores de mensajes del chat.
 *
 * <p>El id es el cursor y el criterio de orden del historial: es monótono dentro de
 * la conversación, mientras que la fecha de creación puede empatar entre mensajes.</p>
 */
public interface MensajeRepository extends JpaRepository<Mensaje, Long> {

    /**
     * Últimos mensajes de la conversación, más recientes primero. El servicio invierte
     * el resultado antes de responder para entregarlos en orden cronológico.
     *
     * @param conversacionId conversación consultada
     * @param pageable limita la cantidad de mensajes (el servicio acota el tamaño)
     * @return página de mensajes, de mayor a menor id
     */
    List<Mensaje> findByConversacionIdOrderByIdDesc(Integer conversacionId, Pageable pageable);

    /**
     * Paginación hacia atrás: mensajes anteriores al cursor indicado, más recientes primero.
     * El id es exclusivo, por lo que no se repite el mensaje ya visto.
     *
     * @param conversacionId conversación consultada
     * @param id id del mensaje más antiguo ya cargado
     * @param pageable tamaño de la página
     * @return mensajes previos al cursor
     */
    List<Mensaje> findByConversacionIdAndIdLessThanOrderByIdDesc(
            Integer conversacionId, Long id, Pageable pageable);

    /**
     * Recuperación después de una reconexión: mensajes posteriores al último id
     * recibido, en orden ascendente para que el cliente los reproduzca en orden.
     *
     * @param conversacionId conversación consultada
     * @param id último id que ya tenía el cliente
     * @param pageable tope de mensajes a recuperar
     * @return mensajes perdidos, de menor a mayor id
     */
    List<Mensaje> findByConversacionIdAndIdGreaterThanOrderByIdAsc(
            Integer conversacionId, Long id, Pageable pageable);

    /**
     * Último mensaje de la conversación, útil como cota de lectura y para resolver
     * el puntero {@code ultimoMensajeId} cuando hace falta recalcularlo.
     *
     * @param conversacionId conversación consultada
     * @return el mensaje de mayor id, o vacío si la conversación no tiene mensajes
     */
    Optional<Mensaje> findTopByConversacionIdOrderByIdDesc(Integer conversacionId);

    /**
     * Busca un mensaje por su clave de idempotencia. La restricción única de la tabla
     * garantiza que no existan dos filas con el mismo par dentro de una conversación.
     *
     * @param conversacionId conversación en la que se reintenta el envío
     * @param clienteMensajeId UUID generado por el cliente
     * @return el mensaje ya persistido, si el reintento corresponde a uno anterior
     */
    Optional<Mensaje> findByConversacionIdAndClienteMensajeId(
            Integer conversacionId, UUID clienteMensajeId);

    /**
     * Conteo simple de mensajes ajenos de una conversación, opcionalmente posteriores
     * a un cursor. No considera la marca de lectura individual de cada participante:
     * para el resumen del chat se usa {@link #contarNoLeidosPorConversacion(String)}.
     *
     * @param conversacionId conversación consultada
     * @param email email del autor que se excluye del conteo
     * @return cantidad de mensajes de otros autores
     */
    long countByConversacionIdAndAutorEmailNot(Integer conversacionId, String email);

    /**
     * Conteo simple de mensajes ajenos posteriores a un id; mismo alcance que el método
     * anterior, con el cursor como límite inferior exclusivo.
     *
     * @param conversacionId conversación consultada
     * @param id cursor exclusivo
     * @param email email del autor que se excluye del conteo
     * @return cantidad de mensajes de otros autores posteriores al cursor
     */
    long countByConversacionIdAndIdGreaterThanAndAutorEmailNot(
            Integer conversacionId, Long id, String email);

    /**
     * Marca como entregados los mensajes ajenos que siguen en ENVIADO, por ejemplo
     * cuando el destinatario consulta el historial. El filtro por autor evita alterar
     * los mensajes propios y el estado de partida evita regresiones desde ENTREGADO o LEIDO.
     *
     * @param conversacionId conversación consultada
     * @param usuarioId id del participante que consulta el historial
     * @param actual estado de partida (ENVIADO)
     * @param nuevo estado destino (ENTREGADO)
     * @return cantidad de mensajes actualizados
     */
    // La actualización es en bloque: limpiar y vaciar el contexto evita devolver
    // entidades con un estado obsoleto dentro de la misma transacción.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Mensaje m set m.estadoEntrega = :nuevo
            where m.conversacion.id = :conversacionId
              and m.autor.id <> :usuarioId
              and m.estadoEntrega = :actual
            """)
    int marcarEntregados(@Param("conversacionId") Integer conversacionId,
                         @Param("usuarioId") Integer usuarioId,
                         @Param("actual") EstadoEntrega actual,
                         @Param("nuevo") EstadoEntrega nuevo);

    /**
     * Marca como leídos los mensajes ajenos hasta el id indicado. {@code ultimoId} es
     * la cota informada por la conversación; la comparación distinta del estado destino
     * hace la operación idempotente. Un mensaje aún en ENVIADO puede pasar directamente
     * a LEIDO si el destinatario abrió el hilo antes de enviar el ACK.
     *
     * @param conversacionId conversación consultada
     * @param usuarioId id del participante que marca la lectura
     * @param ultimoId id máximo de mensaje incluido en la marca
     * @param nuevo estado destino (LEIDO)
     * @return cantidad de mensajes actualizados
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Mensaje m set m.estadoEntrega = :nuevo
            where m.conversacion.id = :conversacionId
              and m.autor.id <> :usuarioId
              and m.id <= :ultimoId
              and m.estadoEntrega <> :nuevo
            """)
    int marcarLeidos(@Param("conversacionId") Integer conversacionId,
                     @Param("usuarioId") Integer usuarioId,
                     @Param("ultimoId") Long ultimoId,
                     @Param("nuevo") EstadoEntrega nuevo);

    /**
     * Cuenta en una sola consulta los mensajes no leídos de cada conversación del usuario.
     * Las condiciones van en el JOIN, no en el WHERE, para que el LEFT JOIN conserve las
     * conversaciones sin mensajes ajenos: se excluyen los propios y se aplica el umbral
     * individual {@code ultimoMensajeLeidoId} de cada participante. El WHERE acota las
     * filas a las conversaciones donde el usuario participa.
     *
     * @param email email del usuario autenticado
     * @return filas con {id de conversación, cantidad de no leídos}; el servicio las
     *         convierte a un mapa para el listado de resúmenes
     */
    @Query("""
            SELECT cp.conversacion.id, COUNT(m)
            FROM ConversacionParticipante cp
            LEFT JOIN Mensaje m ON m.conversacion = cp.conversacion
                AND m.autor.email <> :email
                AND (cp.ultimoMensajeLeidoId IS NULL OR m.id > cp.ultimoMensajeLeidoId)
            WHERE cp.usuario.email = :email
            GROUP BY cp.conversacion.id
            """)
    List<Object[]> contarNoLeidosPorConversacion(@Param("email") String email);
}