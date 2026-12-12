package com.gg.turnlook.features.chat;

import com.gg.turnlook.features.chat.dto.ConversacionResumenDTO;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a las conversaciones; la unicidad por turno se resuelve aquí y en el índice de la tabla. */
public interface ConversacionRepository extends JpaRepository<Conversacion, Integer> {

    String CONVERSACIONES_DEL_PARTICIPANTE = """
            from ConversacionParticipante p
            join p.conversacion c
            left join c.turno t
            """;

    String VENTANA_VISIBLE = """
            where p.usuario.email = :email
              and (t.id is null or t.estado is null or (
                t.estado not in (com.gg.turnlook.features.turno.EstadoTurno.CANCELADO,
                                 com.gg.turnlook.features.turno.EstadoTurno.PAGO_RECHAZADO)
                and (t.estado <> com.gg.turnlook.features.turno.EstadoTurno.REALIZADO
                     or coalesce(t.fechaModificacionEstado, t.fechaHora) >= :desde)
              ))
            """;

    String ES_NO_LEIDO = """
            m.conversacion = c and m.autor.id <> p.usuario.id
            and (p.ultimoMensajeLeidoId is null or m.id > p.ultimoMensajeLeidoId)
            """;

    String RESUMEN_VISIBLE = """
            select new com.gg.turnlook.features.chat.dto.ConversacionResumenDTO(
                c.id, s.id, s.nombre, foto.url, t.id, servicio.nombre,
                case when cliente.id is not null then trim(concat(cliente.nombre, ' ', cliente.apellido)) end,
                cliente.id,
                case when profesional.id is not null then trim(concat(profesional.nombre, ' ', profesional.apellido)) end,
                profesional.id, c.fechaCreacion, ultimo.contenido, ultimo.fechaCreacion,
                (select count(m) from Mensaje m where
            """ + ES_NO_LEIDO + """
                ), coalesce((select min(concat(u.nombre, ' ', u.apellido))
                    from ConversacionParticipante otro join otro.usuario u
                    where otro.conversacion = c and u.id <> p.usuario.id), 'Sin interlocutor'),
                case when cliente.id = p.usuario.id then 'CLIENTE' else 'EMPLEADO' end
            )
            """ + CONVERSACIONES_DEL_PARTICIPANTE + """
            join c.sucursal s
            left join s.fotoPerfil foto
            left join t.servicio servicio
            left join t.cliente cliente
            left join t.empleado profesional
            left join Mensaje ultimo on ultimo.id = c.ultimoMensajeId
            """ + VENTANA_VISIBLE;

    @Query(value = RESUMEN_VISIBLE + """
            order by coalesce(ultimo.fechaCreacion, c.fechaCreacion) desc, c.id desc
            """, countQuery = "select count(p)\n" + CONVERSACIONES_DEL_PARTICIPANTE + VENTANA_VISIBLE)
    Page<ConversacionResumenDTO> listarVisibles(
            @Param("email") String email, @Param("desde") LocalDateTime desde, Pageable pageable);

    @Query(RESUMEN_VISIBLE + "and c.id = :id")
    Optional<ConversacionResumenDTO> buscarResumenVisible(
            @Param("id") Integer id, @Param("email") String email, @Param("desde") LocalDateTime desde);

    @Query("select count(m)\n" + CONVERSACIONES_DEL_PARTICIPANTE
            + "join Mensaje m on\n" + ES_NO_LEIDO + VENTANA_VISIBLE)
    long contarNoLeidosVisibles(@Param("email") String email, @Param("desde") LocalDateTime desde);

    @EntityGraph(attributePaths = {"sucursal.fotoPerfil", "turno.servicio", "turno.cliente", "turno.empleado"})
    Optional<Conversacion> findDetalleById(Integer id);

    /**
     * Devuelve la conversación de un turno, si ya fue creada.
     * Permite que la creación sea idempotente: dos llamadas para el mismo turno
     * reutilizan la conversación existente en lugar de generar otra.
     *
     * @param turnoId identificador del turno origen
     * @return la conversación asociada, o {@code Optional.empty()} si aún no existe
     */
    Optional<Conversacion> findByTurnoId(Integer turnoId);
}
