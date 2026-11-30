package com.gg.turnlook.auth;
import com.gg.turnlook.features.usuario.*;
import com.gg.turnlook.common.exception.UnauthorizedException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
/**
 * Centraliza el bloqueo pesimista de usuarios para operaciones sensibles de autenticación.
 * Tras adquirir el lock, refresca la entidad administrada para evitar trabajar con credenciales obsoletas.
 */
@Component @RequiredArgsConstructor
public class BloqueoUsuario {
    private final UsuarioRepository usuarios;
    private final EntityManager entityManager;

    /**
     * Bloquea el usuario por id y devuelve su estado actualizado desde la base.
     *
     * @param id identificador del usuario
     * @return usuario bloqueado y refrescado
     * @throws UnauthorizedException si el usuario no existe o no está disponible
     */
    public Usuario bloquear(Integer id) {
        Usuario usuario = usuarios.bloquearPorId(id).orElseThrow(() -> new UnauthorizedException("Usuario no disponible"));
        entityManager.refresh(usuario);
        return usuario;
    }
}
