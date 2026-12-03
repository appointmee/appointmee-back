package com.gg.turnlook.auth;
import com.gg.turnlook.auth.dto.*;
import com.gg.turnlook.auth.jwt.JwtService;
import com.gg.turnlook.auth.refresh.*;
import com.gg.turnlook.auth.password.PasswordResetTokenRepository;
import com.gg.turnlook.common.exception.UnauthorizedException;
import com.gg.turnlook.features.usuario.*;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/**
 * Orquesta los casos de uso principales de autenticación.
 * Coordina login, renovación de sesión, logout, verificación de email y cambio de contraseña,
 * aplicando bloqueos de usuario, emisión/revocación de tokens y publicación de eventos de seguridad.
 */
@Service @RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarios;
    private final com.gg.turnlook.auth.BloqueoUsuario bloqueo;
    private final JwtService jwt;
    private final RefreshTokenService refresh;
    private final RefreshTokenRepository refreshRepository;
    private final PasswordResetTokenRepository resetRepository;
    private final PasswordEncoder encoder;
    private final com.gg.turnlook.features.verificacion.VerificacionEmailService verificacionEmail;
    private final com.gg.turnlook.features.verificacion.VerificacionAccesoService accesoVerificacion;
    private final org.springframework.context.ApplicationEventPublisher events;
    /**
     * Autentica un usuario activo mediante email y contraseña.
     * Normaliza el email, bloquea la fila del usuario para serializar operaciones sensibles,
     * valida credenciales con Spring Security y recién después informa si el email no está verificado,
     * evitando exponer el estado de verificación antes de confirmar la contraseña.
     *
     * @param request credenciales ingresadas
     * @return tokens de acceso y refresco para la sesión
     * @throws BadCredentialsException si el usuario no existe, está inactivo o la contraseña es incorrecta
     * @throws com.gg.turnlook.common.exception.EmailNoVerificadoException si las credenciales son válidas pero la cuenta no verificó su email
     */
    @Transactional
    public LoginResponseDTO login(LoginDTO request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        Integer usuarioId = usuarios.findIdByEmailAndActivoTrue(email)
                .orElseThrow(() -> new BadCredentialsException("Credenciales incorrectas"));
        Usuario usuario = bloqueo.bloquear(usuarioId);
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.getPass()));
        if (!usuario.isActivo()) throw new BadCredentialsException("Credenciales incorrectas");

        if (!usuario.isEmailVerificado()) {
            throw new com.gg.turnlook.common.exception.EmailNoVerificadoException(jwt.generarTokenVerificacion(usuario));
        }
        return tokens(usuario);
    }
    /**
     * Confirma el código de verificación de email y, si la confirmación es exitosa, emite una sesión.
     * No revierte la transacción ante {@link com.gg.turnlook.common.exception.CodigoVerificacionException}
     * para preservar efectos de control como intentos o estado de verificación manejados por el servicio de verificación.
     *
     * @param email email de la cuenta a verificar
     * @param codigo código ingresado por el usuario
     * @param ticket token temporal que autoriza el flujo de verificación
     * @return respuesta con sesión y datos básicos del perfil
     */
    @Transactional(noRollbackFor = com.gg.turnlook.common.exception.CodigoVerificacionException.class)
    public VerificacionEmailResponse verificarEmail(String email, String codigo, String ticket) {
        verificacionEmail.confirmarConAcceso(email, codigo, ticket);
        return completarVerificacion(email, ticket);
    }

    /**
     * Completa el flujo de verificación para una cuenta ya verificada.
     * Valida el ticket de acceso, exige que el email esté verificado y devuelve tokens junto con el perfil mínimo.
     *
     * @param email email de la cuenta
     * @param ticket token temporal que autoriza el flujo de verificación
     * @return respuesta con tokens de sesión y perfil del usuario
     * @throws com.gg.turnlook.common.exception.BadRequestException si la cuenta aún no está verificada
     */
    @Transactional
    public VerificacionEmailResponse completarVerificacion(String email, String ticket) {
        Usuario usuario = accesoVerificacion.validar(email, ticket);
        if (!usuario.isEmailVerificado()) throw new com.gg.turnlook.common.exception.BadRequestException("La cuenta todavía no está verificada");
        LoginResponseDTO sesion = tokens(usuario);

        var perfil = new com.gg.turnlook.features.usuario.dto.UsuarioMeDTO(
                usuario.getId(),
                usuario.getRoles().stream().map(r -> r.getRol().name()).collect(java.util.stream.Collectors.toSet()),
                com.gg.turnlook.features.usuario.FotoPerfilUsuario.resolver(usuario.getFotoPerfil()));

        return new VerificacionEmailResponse("Tu cuenta fue verificada correctamente.",
                sesion.getToken(), sesion.getToken(), sesion.getRefreshToken(), sesion.getExpiresIn(), perfil);
    }

    /**
     * Renueva la sesión validando el refresh token y emitiendo un nuevo par de tokens.
     *
     * @param token refresh token recibido del cliente
     * @return nuevos tokens de sesión
     */
    @Transactional
    public LoginResponseDTO renovar(String token) { return tokens(refresh.validar(token)); }

    /**
     * Genera la respuesta de autenticación con access token JWT, refresh token persistido y TTL del access token.
     *
     * @param usuario usuario autenticado
     * @return DTO con credenciales de sesión
     */
    private LoginResponseDTO tokens(Usuario usuario) {
        return new LoginResponseDTO(jwt.generarToken(usuario), refresh.emitir(usuario), jwt.getTtlSeconds());
    }

    /**
     * Cierra la sesión activa del usuario revocando todos sus refresh tokens.
     *
     * @param email email del usuario autenticado
     */
    @Transactional
    public void logout(String email) {
        Usuario usuario = bloquear(email);
        refreshRepository.revocarPorUsuario(usuario.getId());
    }
    /**
     * Cambia la contraseña del usuario autenticado.
     * Verifica la contraseña actual, impide reutilizarla, incrementa la versión de credenciales para invalidar JWT emitidos
     * y revoca refresh/reset tokens antes de publicar el evento de aviso por correo.
     *
     * @param email email del usuario autenticado
     * @param request contraseña actual y nueva contraseña
     * @throws com.gg.turnlook.common.exception.PasswordChangeException si la contraseña actual es inválida o la nueva reutiliza la actual
     */
    @Transactional
    public void cambiarPassword(String email, ChangePasswordRequest request) {
        Usuario usuario = bloquear(email);
        if (!encoder.matches(request.currentPassword(), usuario.getPassword())) {
            throw new com.gg.turnlook.common.exception.PasswordChangeException(
                    "CURRENT_PASSWORD_INVALID", "La contraseña actual es incorrecta.");
        }
        if (encoder.matches(request.newPassword(), usuario.getPassword())) {
            throw new com.gg.turnlook.common.exception.PasswordChangeException(
                    "NEW_PASSWORD_REUSED", "La nueva contraseña debe ser distinta de la actual.");
        }
        usuario.setPassword(encoder.encode(request.newPassword()));
        usuario.setCredencialesVersion(usuario.getCredencialesVersion() + 1);
        refreshRepository.revocarPorUsuario(usuario.getId());
        resetRepository.revocarPorUsuario(usuario.getId());
        events.publishEvent(new com.gg.turnlook.auth.password.PasswordChangedEvent(usuario.getEmail()));
    }

    /**
     * Resuelve y bloquea un usuario activo por email para operaciones que requieren consistencia de credenciales.
     *
     * @param email email normalizado del usuario
     * @return usuario bloqueado y actualizado
     * @throws UnauthorizedException si no existe un usuario activo con ese email
     */
    private Usuario bloquear(String email) {
        Usuario usuario = usuarios.findByEmailAndActivoTrue(email).orElseThrow(() -> new UnauthorizedException("Sesión inválida"));
        return bloqueo.bloquear(usuario.getId());
    }
}
