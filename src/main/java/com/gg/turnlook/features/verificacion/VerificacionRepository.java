package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Consultas de códigos de verificación por usuario, canal y destinatario. */
public interface VerificacionRepository  extends JpaRepository<Verificacion,Long> {

    /**
     * Último código de un usuario para un canal, cualquiera sea el destinatario.
     * El desempate por id hace estable el orden si comparten fechaCreacion.
     *
     * @return el código más reciente, si existe
     */
    Optional<Verificacion> findFirstByUsuarioIdAndCanalOrderByFechaCreacionDescIdDesc(
            Integer usuarioId, CanalVerificacion canal);

    /**
     * Último código enviado a un destinatario concreto; lo usa la activación
     * del email y la confirmación del cambio de correo.
     *
     * @return el código más reciente para la tripleta, si existe
     */
    Optional<Verificacion> findFirstByUsuarioIdAndCanalAndDestinatarioOrderByFechaCreacionDescIdDesc(
            Integer usuarioId, CanalVerificacion canal, String destinatario);

    /**
     * Total de códigos enviados a un destinatario; permite aplicar una espera
     * corta al primero y más larga a los reenvíos.
     *
     * @return cantidad de registros para la tripleta
     */
    long countByUsuarioIdAndCanalAndDestinatario(Integer usuarioId, CanalVerificacion canal, String destinatario);

    /**
     * Actualización en bloque que marca como usados todos los códigos vigentes
     * del usuario, sin cargar entidades. Se invoca al emitir uno nuevo y al
     * revocar accesos.
     *
     * @param usuarioId usuario cuyos códigos se invalidan
     * @param ahora valor que se persiste en fechaUso
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update Verificacion v set v.fechaUso = :ahora where v.usuario.id = :usuarioId and v.fechaUso is null")
    void invalidarPorUsuario(Integer usuarioId, java.time.Instant ahora);

    /**
     * Último código genérico enviado a un destinatario, sin usuario asociado.
     *
     * @return el código más reciente del par canal/destinatario
     */
    Optional<Verificacion> findFirstByCanalAndDestinatarioOrderByFechaCreacionDesc(
            CanalVerificacion canal,
            String destinatario);

}
