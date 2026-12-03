package com.gg.turnlook.auth.refresh;
import com.gg.turnlook.auth.TokenSeguro;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.usuario.*;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
/**
 * Emite y valida refresh tokens opacos.
 * Serializa escrituras por usuario mediante bloqueo pesimista para evitar rotaciones concurrentes inconsistentes.
 */
@Service @RequiredArgsConstructor
public class RefreshTokenService {
    private final RefreshTokenRepository repository;
    private final com.gg.turnlook.auth.BloqueoUsuario bloqueo;
    /** TTL del refresh token en segundos; por defecto 7 d�as. */
    @Value("${auth.refresh-ttl-seconds:604800}") private long ttl;

    /**
     * Emite un nuevo refresh token para el usuario, reemplazando el registro existente.
     * El token original se devuelve al cliente; solo su hash se persiste.
     *
     * @param usuario usuario autenticado
     * @return refresh token opaco generado
     */
    @Transactional
    public String emitir(Usuario usuario) {
        bloqueo.bloquear(usuario.getId());
        RefreshToken registro = repository.findByUsuarioId(usuario.getId()).orElseGet(RefreshToken::new);
        String token = TokenSeguro.generar();
        registro.setUsuario(usuario);
        registro.setTokenHash(TokenSeguro.hash(token));
        registro.setFechaVencimiento(Instant.now().plusSeconds(ttl));
        repository.save(registro);
        return token;
    }

    /**
     * Valida un refresh token y devuelve el usuario asociado si la sesi�n sigue siendo v�lida.
     * Tras obtener el lock del usuario, vuelve a consultar por hash para cubrir rotaciones concurrentes.
     *
     * @param token refresh token recibido del cliente
     * @return usuario due�o del token v�lido
     * @throws UnauthorizedException si el token es inv�lido, vencido, o el usuario no est� activo/verificado
     */
    @Transactional
    public Usuario validar(String token) {
        String hash = TokenSeguro.hash(token);
        RefreshToken encontrado = repository.findByTokenHash(hash).orElseThrow(RefreshTokenService::invalido);
        Usuario usuario = bloqueo.bloquear(encontrado.getUsuario().getId());
        RefreshToken actual = repository.findByTokenHash(hash).orElseThrow(RefreshTokenService::invalido);
        if (!usuario.isActivo() || !usuario.isEmailVerificado() || !Instant.now().isBefore(actual.getFechaVencimiento())) throw invalido();
        return usuario;
    }

    /**
     * Excepci�n est�ndar para refresh tokens no v�lidos o vencidos.
     *
     * @return excepci�n de no autorizado
     */
    public static UnauthorizedException invalido() { return new UnauthorizedException("Refresh token inválido o vencido"); }
}
