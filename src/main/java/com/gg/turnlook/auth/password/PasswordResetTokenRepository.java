package com.gg.turnlook.auth.password;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
/**
 * Acceso a tokens de recuperación de contraseña.
 * Las consultas soportan búsqueda por hash, control de cooldown por usuario y revocación masiva.
 */
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    /**
     * Busca un token por el hash SHA-256 almacenado.
     *
     * @param hash hash del token recibido
     * @return token encontrado, si existe
     */
    Optional<PasswordResetToken> findByTokenHash(String hash);

    /**
     * Obtiene el token más reciente del usuario según fecha de vencimiento, usado para aplicar cooldown.
     *
     * @param usuarioId identificador del usuario
     * @return token más reciente, si existe
     */
    Optional<PasswordResetToken> findFirstByUsuarioIdOrderByFechaVencimientoDesc(Integer usuarioId);

    /**
     * Elimina todos los tokens de recuperación del usuario, invalidando enlaces anteriores.
     *
     * @param usuarioId identificador del usuario
     */
    @Modifying
    @Query("delete from PasswordResetToken t where t.usuario.id = :usuarioId")
    void revocarPorUsuario(Integer usuarioId);
}
