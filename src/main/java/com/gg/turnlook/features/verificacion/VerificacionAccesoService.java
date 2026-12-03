package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.auth.jwt.JwtService;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.usuario.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida el ticket de verificación que se entrega a una cuenta sin email
 * verificado. El JWT contiene id, email (subject) y versión de credenciales:
 * si la cuenta se dio de baja, cambió de correo o cambió la contraseña, el
 * ticket deja de servir y hay que volver a iniciar sesión.
 */
@Service @RequiredArgsConstructor
public class VerificacionAccesoService {
    private final JwtService jwt;
    private final BloqueoUsuario bloqueo;

    /**
     * Valida el ticket y comprueba que corresponda al usuario activo y a su
     * correo y versión de credenciales actuales, todo bajo bloqueo pesimista.
     *
     * @param email correo declarado por el cliente
     * @param ticket JWT de verificación enviado en la cabecera
     * @return el usuario autorizado a continuar el flujo de verificación
     * @throws UnauthorizedException si el ticket es inválido o ya no corresponde
     */
    @Transactional
    public Usuario validar(String email, String ticket) {
        Claims claims;
        try {
            claims = jwt.validarTokenVerificacion(ticket);
        } catch (JwtException | IllegalArgumentException e) {
            throw new UnauthorizedException("Volvé a iniciar sesión para verificar tu cuenta");
        }
        // El id se toma del ticket, no del correo recibido: el correo solo se
        // comprueba después de cargar y bloquear al usuario.
        Integer id = claims.get("id", Integer.class);
        if (id == null) throw new UnauthorizedException("Acceso de verificación inválido");
        Usuario usuario = bloqueo.bloquear(id);
        if (!usuario.isActivo() || !usuario.getEmail().equals(email.trim().toLowerCase(Locale.ROOT))
                || !usuario.getEmail().equals(claims.getSubject())
                || !Integer.valueOf(usuario.getCredencialesVersion()).equals(claims.get("version", Integer.class))) {
            throw new UnauthorizedException("Acceso de verificación inválido");
        }
        return usuario;
    }
}
