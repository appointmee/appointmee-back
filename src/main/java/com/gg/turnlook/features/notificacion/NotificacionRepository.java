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
 */
public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    default Page<Notificacion> listarPorUsuario(String email, Boolean leida, Pageable pageable) {
        return listarPorUsuario(email, null, leida, pageable);
    }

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

    Optional<Notificacion> findByIdAndUsuarioEmail(Integer id, String email);

    @Query("""
            select count(n)
            from Notificacion n
            where n.usuario.email = :email and n.leida = false
            """)
    long contarNoLeidas(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notificacion n set n.leida = true
            where n.usuario.email = :email
              and n.leida = false
              and (:tipo is null or n.tipo = :tipo)
            """)
    int marcarTodasLeidas(@Param("email") String email, @Param("tipo") TipoNotificacion tipo);

    boolean existsByUsuarioEmailAndClaveEvento(String email, String claveEvento);
}
