package com.gg.turnlook.auth.password;
import com.gg.turnlook.auth.TokenSeguro;
import com.gg.turnlook.auth.dto.EstadoRecuperacionResponse;
import com.gg.turnlook.auth.refresh.RefreshTokenRepository;
import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.features.usuario.*;
import com.gg.turnlook.features.verificacion.canalEnvio.EmailService;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/**
 * Gestiona el flujo de recuperaciÃ³n de contraseÃ±a mediante tokens de un solo uso.
 * Genera tokens con cooldown, valida enlaces y restablece credenciales revocando sesiones/tokens previos.
 */
@Service @RequiredArgsConstructor
public class PasswordResetService {
    private final PasswordResetTokenRepository repository;
    private final RefreshTokenRepository refreshTokens;
    private final UsuarioRepository usuarios;
    private final com.gg.turnlook.auth.BloqueoUsuario bloqueo;
    private final PasswordEncoder encoder;
    private final EmailService email;
    private final org.springframework.context.ApplicationEventPublisher events;
    /** TTL del token de recuperaciÃ³n en segundos; por defecto 15 minutos. */
    @Value("${auth.password-reset-ttl-seconds:900}") private long ttl;
    /** URL base del frontend donde el usuario completa el restablecimiento. */
    @Value("${auth.password-reset-url:http://localhost:4200/reset-password}") private String resetUrl;
    /**
     * Solicita un correo de recuperaciÃ³n para un usuario activo.
     * Si el email no existe o no estÃ¡ activo, no hace nada para preservar la respuesta pÃºblica genÃ©rica.
     * Aplica un cooldown silencioso de 60 segundos desde la emisiÃ³n del Ãºltimo token y revoca tokens previos antes de crear uno nuevo.
     *
     * @param destinatario email ingresado por el usuario
     */
    @Transactional
    public void solicitar(String destinatario) {
        usuarios.findByEmailAndActivoTrue(destinatario.trim().toLowerCase(Locale.ROOT)).ifPresent(encontrado -> {
            Usuario usuario = bloqueo.bloquear(encontrado.getId());
            if (!usuario.isActivo()) return;
            // Cooldown silencioso: la respuesta pÃºblica no debe revelar si se enviÃ³ o se omitiÃ³ por frecuencia.
            if (repository.findFirstByUsuarioIdOrderByFechaVencimientoDesc(usuario.getId())
                    .filter(t -> Instant.now().isBefore(t.getFechaVencimiento().minusSeconds(ttl).plusSeconds(60)))
                    .isPresent()) return;
            repository.revocarPorUsuario(usuario.getId());
            String token = TokenSeguro.generar();
            PasswordResetToken registro = new PasswordResetToken();
            registro.setUsuario(usuario);
            registro.setTokenHash(TokenSeguro.hash(token));
            registro.setFechaVencimiento(Instant.now().plusSeconds(ttl));
            repository.save(registro);
            email.enviarRecuperacion(usuario.getEmail(), resetUrl + (resetUrl.contains("?") ? "&" : "?") + "token=" + token, ttl / 60);
        });
    }
    /**
     * Restablece la contraseña usando un token de recuperación válido y no utilizado.
     * Reconsulta el token tras bloquear al usuario para evitar consumirlo en carreras concurrentes,
     * incrementa la versión de credenciales y revoca refresh/reset tokens activos.
     *
     * @param token token de recuperación recibido por email
     * @param password nueva contraseña en texto plano, que será codificada
     * @throws BadRequestException si el token es inválido, vencido, ya usado o el usuario no está activo
     */
    @Transactional
    public void restablecer(String token, String password) {
        String hash = TokenSeguro.hash(token);
        PasswordResetToken encontrado = repository.findByTokenHash(hash).orElseThrow(PasswordResetService::invalido);
        Usuario usuario = bloqueo.bloquear(encontrado.getUsuario().getId());
        PasswordResetToken actual = repository.findByTokenHash(hash).orElseThrow(PasswordResetService::invalido);
        if (!usuario.isActivo() || actual.getFechaUso() != null || !Instant.now().isBefore(actual.getFechaVencimiento())) throw invalido();
        usuario.setPassword(encoder.encode(password));
        usuario.setCredencialesVersion(usuario.getCredencialesVersion() + 1);
        refreshTokens.revocarPorUsuario(usuario.getId());
        repository.revocarPorUsuario(usuario.getId());
        events.publishEvent(new PasswordChangedEvent(usuario.getEmail()));
    }
    /**
     * Consulta la vigencia de un enlace de recuperación sin consumirlo.
     *
     * @param token token de recuperación recibido por email
     * @return estado del enlace y segundos restantes hasta su vencimiento
     */
    @Transactional(readOnly = true)
    public EstadoRecuperacionResponse validarEnlace(String token) {
        return repository.findByTokenHash(TokenSeguro.hash(token))
                .filter(registro -> registro.getFechaUso() == null && registro.getUsuario().isActivo())
                .map(registro -> {
                    long segundos = java.time.Duration.between(Instant.now(), registro.getFechaVencimiento()).toSeconds();
                    return new EstadoRecuperacionResponse(segundos > 0, Math.max(0, segundos));
                })
                .orElseGet(() -> new EstadoRecuperacionResponse(false, 0));
    }

    /**
     * Construye la excepción estándar para tokens de recuperación no utilizables.
     *
     * @return excepción de solicitud inválida
     */
    private static BadRequestException invalido() { return new BadRequestException("Token inválido, vencido o utilizado"); }
}
