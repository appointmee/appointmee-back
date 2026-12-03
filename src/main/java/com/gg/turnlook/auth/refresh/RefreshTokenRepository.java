package com.gg.turnlook.auth.refresh;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
/**
 * Acceso a refresh tokens persistidos.
 * Permite localizar tokens por hash o usuario y revocar todos los tokens de una cuenta.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    /**
     * Busca un refresh token por su hash persistido.
     *
     * @param hash hash SHA-256 del token recibido
     * @return token encontrado, si existe
     */
    Optional<RefreshToken> findByTokenHash(String hash);

    /**
     * Busca el refresh token asociado a un usuario.
     *
     * @param usuarioId identificador del usuario
     * @return token del usuario, si existe
     */
    Optional<RefreshToken> findByUsuarioId(Integer usuarioId);

    /**
     * Revoca todos los refresh tokens del usuario eliminando sus registros.
     *
     * @param usuarioId identificador del usuario
     */
    @Modifying
    @Query("delete from RefreshToken t where t.usuario.id = :usuarioId")
    void revocarPorUsuario(Integer usuarioId);
}
