package com.gg.turnlook.features.chat;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Consultas de participación: determinan quién puede leer o escribir en cada chat
 * y resuelven los destinatarios de las notificaciones de mensajes nuevos.
 */
public interface ConversacionParticipanteRepository
        extends JpaRepository<ConversacionParticipante, Integer> {

    /**
     * Participación de un usuario en una conversación; es la comprobación de permisos
     * usada por los servicios REST y por el interceptor WebSocket.
     *
     * @param conversacionId conversación consultada
     * @param email email del usuario autenticado
     * @return la participación, o vacío si el usuario no es parte del chat
     */
    Optional<ConversacionParticipante> findByConversacionIdAndUsuarioEmail(
            Integer conversacionId, String email);

    /**
     * Participantes de una conversación, necesarios para derivar roles y destinatarios.
     *
     * @param conversacionId conversación consultada
     * @return todas las participaciones registradas
     */
    @EntityGraph(attributePaths = "usuario")
    List<ConversacionParticipante> findByConversacionId(Integer conversacionId);

    /**
     * Participantes de varias conversaciones en una sola consulta: evita el problema
     * de N+1 consultas al armar el listado de resúmenes del usuario.
     *
     * @param conversacionIds identificadores de las conversaciones del listado
     * @return participaciones agrupables por conversación en memoria
     */
    List<ConversacionParticipante> findByConversacionIdIn(List<Integer> conversacionIds);

    /**
     * Conversaciones en las que participa un usuario, con las más recientes primero.
     * El orden por id de conversación es un criterio estable de recencia, no por fecha
     * del último mensaje; el resumen se ordena después por {@code ultimoMensajeFecha}.
     *
     * @param email email del usuario autenticado
     * @return sus participaciones, de la conversación más nueva a la más antigua
     */
    List<ConversacionParticipante> findByUsuarioEmailOrderByConversacionIdDesc(String email);
}
