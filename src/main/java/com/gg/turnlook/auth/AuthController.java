package com.gg.turnlook.auth;
import com.gg.turnlook.auth.dto.*;
import com.gg.turnlook.auth.password.PasswordResetService;
import com.gg.turnlook.features.usuario.UsuarioService;
import com.gg.turnlook.features.usuario.dto.UsuarioCrearDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
/**
 * Expone los endpoints HTTP de autenticación, registro, recuperación de contraseña y verificación de email.
 * Delega la lógica de negocio en los servicios correspondientes y traduce sus resultados a respuestas HTTP.
 */
@RestController @RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;
    private final UsuarioService usuarios;
    private final PasswordResetService passwords;
    private final com.gg.turnlook.features.verificacion.VerificacionEmailService verificacionEmail;
    /**
     * Autentica credenciales y devuelve tokens de sesión cuando la cuenta está activa y verificada.
     *
     * @param request credenciales de acceso
     * @return tokens de acceso y refresco
     */
    @PostMapping({"/auth/login", "/usuarios/inicio-sesion"})
    public LoginResponseDTO login(@Valid @RequestBody LoginDTO request) { return auth.login(request); }

    /**
     * Registra un nuevo usuario y dispara el envío del correo de verificación.
     * La respuesta es genérica respecto al inicio de sesión porque la cuenta requiere verificación previa.
     *
     * @param request datos de alta del usuario
     * @return mensaje de confirmación con estado HTTP 201
     */
    @PostMapping({"/auth/register", "/usuarios/crear"})
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody UsuarioCrearDTO request) {
        usuarios.crearUsuario(request);
        enviarVerificacion(request.getEmail());
        return ResponseEntity.status(201).body(new MessageResponse("Se creó al usuario. Verificá tu email para iniciar sesión."));
    }

    /**
     * Renueva la sesión a partir de un refresh token válido.
     *
     * @param request token de refresco
     * @return nuevos tokens de sesión
     */
    @PostMapping("/auth/refresh")
    public LoginResponseDTO refresh(@Valid @RequestBody RefreshTokenRequest request) { return auth.renovar(request.refreshToken()); }

    /**
     * Cierra la sesión revocando los refresh tokens del usuario autenticado.
     *
     * @param email email del usuario autenticado, resuelto por Spring Security
     * @return mensaje de confirmación
     */
    @PostMapping("/auth/logout")
    public MessageResponse logout(@AuthenticationPrincipal String email) {
        auth.logout(email); return new MessageResponse("Sesión cerrada");
    }
    /**
     * Inicia el flujo de recuperación de contraseña.
     * La respuesta es deliberadamente ambigua para no revelar si el correo existe, incluso ante fallas del proveedor de email.
     *
     * @param request email a recuperar
     * @return mensaje genérico de recuperación
     */
    @PostMapping("/auth/forgot-password")
    public MessageResponse forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        try {
            passwords.solicitar(request.email());
        } catch (org.springframework.web.client.RestClientException e) {
            // No se expone si el correo existe o si falló el proveedor externo.
            org.slf4j.LoggerFactory.getLogger(AuthController.class).warn("No se pudo enviar el correo de recuperación");
        }
        return new MessageResponse("Si el correo está registrado, recibirás un enlace de recuperación.");
    }

    /**
     * Restablece la contraseña usando un token de recuperación válido.
     *
     * @param request token de recuperación y nueva contraseña
     * @return mensaje de confirmación
     */
    @PostMapping("/auth/reset-password")
    public MessageResponse reset(@Valid @RequestBody ResetPasswordRequest request) {
        passwords.restablecer(request.token(), request.newPassword());
        return new MessageResponse("Contraseña restablecida. Iniciá sesión nuevamente.");
    }

    /**
     * Valida si un enlace de recuperación sigue vigente sin consumirlo.
     * Se responde sin cache para evitar que el navegador muestre un estado obsoleto del token.
     *
     * @param request token a validar
     * @return estado de vigencia del enlace
     */
    @PostMapping("/auth/reset-password/validate")
    public ResponseEntity<EstadoRecuperacionResponse> validarRecuperacion(
            @Valid @RequestBody PasswordResetTokenRequest request) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(passwords.validarEnlace(request.token()));
    }

    /**
     * Cambia la contraseña del usuario autenticado tras validar su contraseña actual.
     *
     * @param email email del usuario autenticado
     * @param request contraseña actual y nueva contraseña
     * @return mensaje de confirmación
     */
    @PostMapping("/auth/change-password")
    public MessageResponse change(@AuthenticationPrincipal String email, @Valid @RequestBody ChangePasswordRequest request) {
        auth.cambiarPassword(email, request);
        return new MessageResponse("Contraseña modificada. Iniciá sesión nuevamente.");
    }

    /**
     * Consulta el estado de verificación de email asociado a una cuenta y un ticket de acceso.
     *
     * @param request email a consultar
     * @param ticket token temporal de acceso al flujo de verificación, enviado en cabecera
     * @return estado actual del proceso de verificación
     */
    @PostMapping("/auth/verification-status")
    public EstadoVerificacionResponse estadoVerificacion(@Valid @RequestBody ForgotPasswordRequest request,
            @RequestHeader(value = "X-Verification-Token", required = false) String ticket) {
        return verificacionEmail.consultarEstado(request.email(), ticket);
    }

    /**
     * Solicita o reenvía un código de verificación de email.
     * Si el proveedor de correo falla, responde 503 sin alterar el estado de la cuenta.
     *
     * @param request email y bandera de reenvío
     * @param ticket token temporal de acceso al flujo de verificación
     * @return estado de verificación aceptado o error de servicio no disponible
     */
    @PostMapping("/auth/send-verification")
    public ResponseEntity<?> solicitarVerificacion(@Valid @RequestBody SolicitarVerificacionEmailRequest request,
            @RequestHeader(value = "X-Verification-Token", required = false) String ticket) {
        try {
            return ResponseEntity.accepted().body(verificacionEmail.solicitarConAcceso(request.email(), ticket, Boolean.TRUE.equals(request.reenviar())));
        } catch (org.springframework.web.client.RestClientException e) {
            return ResponseEntity.status(503).body(new MessageResponse("No pudimos enviar el código. Intentá nuevamente."));
        }
    }

    /**
     * Confirma el código de verificación y, si es correcto, completa el acceso devolviendo una sesión.
     *
     * @param request email y código ingresado por el usuario
     * @param ticket token temporal de acceso al flujo de verificación
     * @return respuesta de verificación con sesión y perfil
     */
    @PostMapping("/auth/verify-email")
    public VerificacionEmailResponse verificarEmail(@Valid @RequestBody VerificarEmailRequest request,
            @RequestHeader(value = "X-Verification-Token", required = false) String ticket) {
        return auth.verificarEmail(request.email(), request.codigo(), ticket);
    }

    /**
     * Completa el flujo de verificación para una cuenta ya verificada, emitiendo una sesión.
     *
     * @param request email de la cuenta
     * @param ticket token temporal de acceso al flujo de verificación
     * @return respuesta con sesión y perfil
     */
    @PostMapping("/auth/complete-verification")
    public VerificacionEmailResponse completarVerificacion(@Valid @RequestBody ForgotPasswordRequest request,
            @RequestHeader(value = "X-Verification-Token", required = false) String ticket) {
        return auth.completarVerificacion(request.email(), ticket);
    }

    /**
     * Intenta enviar el correo de verificación tras el registro.
     * La falla del proveedor se registra y no impide la creación de la cuenta.
     *
     * @param email destinatario del correo de verificación
     */
    private void enviarVerificacion(String email) {
        try {
            verificacionEmail.solicitar(email);
        } catch (org.springframework.web.client.RestClientException e) {
            org.slf4j.LoggerFactory.getLogger(AuthController.class).warn("No se pudo enviar el correo de verificación");
        }
    }
}
