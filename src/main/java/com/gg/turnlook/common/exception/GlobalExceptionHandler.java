package com.gg.turnlook.common.exception;

import java.util.HashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;




/**
 * Manejador global de excepciones REST.
 * Traduce excepciones de dominio, validación y seguridad a respuestas HTTP consistentes.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);


    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleJsonInvalido(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", "La solicitud no tiene un formato válido"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> manejarErroresValidacion(MethodArgumentNotValidException ex) {

        Map<String, String> errores = new HashMap<>();

        ex.getBindingResult().getFieldErrors().forEach(error -> {
            errores.put(error.getField(), error.getDefaultMessage());
        });

        return ResponseEntity.status(400).body(errores);
    }


    /** Convierte la falta de verificaci�n de email en un 403 con datos para continuar el flujo. */
    @ExceptionHandler(EmailNoVerificadoException.class)
    public ResponseEntity<?> handleEmailNoVerificado(EmailNoVerificadoException e) {
        return ResponseEntity.status(403).body(Map.of(
                "code", "EMAIL_NOT_VERIFIED",
                "message", e.getMessage(),
                "verificationToken", e.getVerificationToken(),
                "verificationExpiresIn", 900));
    }

    /** Devuelve el c�digo y estado del flujo de verificaci�n; 409 si ya estaba verificada, 400 en otros casos. */
    @ExceptionHandler(CodigoVerificacionException.class)
    public ResponseEntity<?> handleCodigoVerificacion(CodigoVerificacionException e) {
        return ResponseEntity.status("EMAIL_ALREADY_VERIFIED".equals(e.getCode()) ? 409 : 400).body(Map.of(
                "code", e.getCode(), "message", e.getMessage(),
                "attemptsRemaining", e.getEstado().attemptsRemaining(),
                "retryAfterSeconds", e.getEstado().retryAfterSeconds()));
    }

    /** Responde 404 para recursos inexistentes. */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<?> handleNotFound(NotFoundException e){
        return ResponseEntity.status(404).body(e.getMessage());
    }


    /** Responde 401 para sesiones o autenticaciones inv�lidas. */
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<?> handleUnauthorized(UnauthorizedException e){
        return ResponseEntity.status(401).body(e.getMessage());
    }


    /** Responde 403 para accesos denegados por reglas de negocio. */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<?> handleForbidden(ForbiddenException e){
        return ResponseEntity.status(403).body(e.getMessage());
    }


    /** Responde 403 cuando Spring Security deniega autorizaci�n por falta de permisos. */
    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<?> handleAuthorizationDenied(AuthorizationDeniedException e){
        return ResponseEntity.status(403).body("No tenes permisos");
    }


    /** Responde 409 para conflictos; incluye c�digo espec�fico en registros pendientes de verificaci�n. */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<?> handleConflict(ConflictException e){
        if (e instanceof RegistroPendienteVerificacionException) {
            return ResponseEntity.status(409).body(java.util.Map.of(
                    "code", "REGISTRATION_PENDING_VERIFICATION", "message", e.getMessage()));
        }
        return ResponseEntity.status(409).body(e.getMessage());
    }


    /** Responde 400 para errores de solicitud; incluye c�digo cuando es un cambio de contrase�a inv�lido. */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<?> handleBadRequest(BadRequestException e){
        if (e instanceof PasswordChangeException change) {
            return ResponseEntity.badRequest().body(Map.of("code", change.getCode(), "message", change.getMessage()));
        }
        return ResponseEntity.status(400).body(e.getMessage());
    }


    /** Responde 401 con mensaje gen�rico ante credenciales incorrectas. */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<?> handleBadCredentials(BadCredentialsException e){
        return ResponseEntity.status(401).body("Credenciales incorrectas");
    }

    /** Responde 413 cuando la imagen subida supera el tama�o m�ximo permitido. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleImagenDemasiadoGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body("La imagen no puede superar los 5 MB");
    }


    /** Captura no controlada: registra el stack trace y responde 500 gen�rico. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneral(Exception e){
        // No se registra el mensaje ni el stacktrace: pueden incluir URLs, tokens o datos sensibles.
        LOGGER.error("Error no controlado ({})", e.getClass().getSimpleName());
        return ResponseEntity.status(500).body("Error interno del servidor");
    }


}
