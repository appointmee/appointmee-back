package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.auth.BloqueoUsuario;
import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.CodigoVerificacionException;
import com.gg.turnlook.auth.dto.EstadoVerificacionResponse;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioRepository;
import com.gg.turnlook.features.verificacion.canalEnvio.EmailService;
import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Activación del email de una cuenta. El código se asocia al usuario y a su
 * correo, caduca a los cinco minutos y admite cinco intentos. El estado
 * devuelto al cliente informa si hay código vigente, cuándo reintentar y
 * cuántos intentos quedan, sin revelar si el correo existe.
 */
@Service
@RequiredArgsConstructor
public class VerificacionEmailService {

    private final UsuarioRepository usuarios;
    private final VerificacionAccesoService acceso;
    private final VerificacionRepository verificaciones;
    private final BloqueoUsuario bloqueo;
    private final PasswordEncoder encoder;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();


    /**
     * Consulta el estado de la verificación para la sesión de verificación.
     *
     * @param email correo declarado por el cliente
     * @param ticket JWT de verificación
     * @return estado actual: verificado, código enviado, espera e intentos
     */
    @Transactional
    public EstadoVerificacionResponse consultarEstado(String email, String ticket) {
        return estado(acceso.validar(email, ticket), false);
    }

    /**
     * Envía el código si no hay uno vigente o si el cliente pidió reenviarlo.
     * Recargar la pantalla no reemplaza un código todavía válido.
     *
     * @param email correo declarado por el cliente
     * @param ticket JWT de verificación
     * @param reenviar true cuando el cliente pide explícitamente otro código
     * @return estado actualizado, con enviadoAhora en true si se emitió el código
     */
    @Transactional
    public EstadoVerificacionResponse solicitarConAcceso(String email, String ticket, boolean reenviar) {
        Usuario usuario = acceso.validar(email, ticket);
        EstadoVerificacionResponse actual = estado(usuario, false);
        if (actual.verificada() || actual.retryAfterSeconds() > 0) return actual;
        // Recargar o volver al flujo no reemplaza un código que sigue vigente.
        if (!reenviar && actual.enviado()) return actual;
        solicitar(email);
        return estado(usuario, true);
    }

    /**
     * Confirmación protegida por ticket: valida el acceso antes de comprobar el
     * código y conserva el contador de intentos aunque la respuesta sea 400.
     *
     * @param email correo declarado por el cliente
     * @param codigo código recibido
     * @param ticket JWT de verificación
     * @throws CodigoVerificacionException si el código es inválido, venció o agotó intentos
     */
    @Transactional(noRollbackFor = CodigoVerificacionException.class)
    public void confirmarConAcceso(String email, String codigo, String ticket) {
        acceso.validar(email, ticket);
        confirmar(email, codigo);
    }

    /**
     * Calcula el estado de la verificación a partir del último código emitido.
     * El primer envío admite reintento a los 15 segundos y los siguientes a los
     * 60; se informan también segundos de espera, intentos restantes y vigencia.
     *
     * @param usuario usuario bloqueado al que pertenece el código
     * @param enviadoAhora si la operación actual emitió un código nuevo
     * @return estado para el cliente, sin exponer si la cuenta existe
     */
    private EstadoVerificacionResponse estado(Usuario usuario, boolean enviadoAhora) {
        var ultimo = verificaciones.findFirstByUsuarioIdAndCanalAndDestinatarioOrderByFechaCreacionDescIdDesc(
                usuario.getId(), CanalVerificacion.EMAIL, usuario.getEmail());
        if (usuario.isEmailVerificado()) return new EstadoVerificacionResponse(true, false, false, 0, 0, 0);
        if (ultimo.isEmpty() || !usuario.getEmail().equals(ultimo.get().getDestinatario())) {
            return new EstadoVerificacionResponse(false, false, false, 0, 5, 0);
        }
        Verificacion registro = ultimo.get();
        long cantidad = verificaciones.countByUsuarioIdAndCanalAndDestinatario(usuario.getId(), CanalVerificacion.EMAIL, usuario.getEmail());
        long espera = cantidad <= 1 ? 15 : 60;
        java.time.Instant ahora = java.time.Instant.now();
        long restante = Math.max(0, (java.time.Duration.between(ahora, registro.getFechaCreacion().plusSeconds(espera)).toMillis() + 999) / 1000);
        long vigencia = Math.max(0, (java.time.Duration.between(ahora, registro.getFechaVencimiento()).toMillis() + 999) / 1000);
        int intentos = Math.max(0, 5 - registro.getIntentosFallidos());
        boolean enviado = registro.getFechaUso() == null && vigencia > 0 && intentos > 0;
        return new EstadoVerificacionResponse(false, enviado, enviadoAhora, restante, intentos, vigencia);
    }

    /**
     * @param usuario usuario cuya verificación falló
     * @param codigo motivo del fallo informado al cliente
     * @return excepción que arrastra el estado actual para calcular el reintento
     */
    private CodigoVerificacionException fallo(Usuario usuario, String codigo) {
        return new CodigoVerificacionException(codigo, estado(usuario, false));
    }

    /**
     * Emite un código de seis dígitos al correo del usuario, invalidando los
     * anteriores. No hace nada si la cuenta no existe o ya está verificada; el
     * reenvío está limitado por la espera de 15 o 60 segundos.
     *
     * @param email correo declarado por el cliente
     */
    @Transactional
    public void solicitar(String email) {
        String destinatario = normalizar(email);
        var encontrado = usuarios.findByEmailAndActivoTrue(destinatario);
        if (encontrado.isEmpty()) return;

        Usuario usuario = bloqueo.bloquear(encontrado.get().getId());
        if (!usuario.isActivo() || usuario.isEmailVerificado()
                || !destinatario.equals(usuario.getEmail())) return;

        Instant ahora = Instant.now();
        var ultima = verificaciones.findFirstByUsuarioIdAndCanalAndDestinatarioOrderByFechaCreacionDescIdDesc(
                usuario.getId(), CanalVerificacion.EMAIL, usuario.getEmail());

        long envios = verificaciones.countByUsuarioIdAndCanalAndDestinatario(
                usuario.getId(), CanalVerificacion.EMAIL, destinatario);
        long espera = envios <= 1 ? 15 : 60;

        // Primer reenvío a los 15 segundos; los siguientes a los 60.
        if (ultima.isPresent() && ahora.isBefore(ultima.get().getFechaCreacion().plusSeconds(espera))) return;

        verificaciones.invalidarPorUsuario(usuario.getId(), ahora);
        String codigo;
        do {
            codigo = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        } while (ultima.isPresent() && encoder.matches(codigo, ultima.get().getCodigoHash()));
        verificaciones.save(Verificacion.builder()
                .usuario(usuario)
                .canal(CanalVerificacion.EMAIL)
                .destinatario(destinatario)
                .codigoHash(encoder.encode(codigo))
                .fechaCreacion(ahora)
                .fechaVencimiento(ahora.plusSeconds(300))
                .intentosFallidos(0)
                .build());
        emailService.enviarCodigo(destinatario, codigo);
    }


    /**
     * Valida el código contra el último emitido y activa el email del usuario.
     * Cada fallo incrementa el contador; noRollbackFor es necesario para que ese
     * incremento se persista aunque la respuesta sea 400.
     *
     * @param email correo declarado por el cliente
     * @param codigo código de seis dígitos recibido
     * @throws CodigoVerificacionException si el código es inválido, venció o agotó intentos
     * @throws BadRequestException si el usuario no existe o ya está verificado
     */
    @Transactional(noRollbackFor = CodigoVerificacionException.class)
    public void confirmar(String email, String codigo) {
        String destinatario = normalizar(email);
        Usuario encontrado = usuarios.findByEmailAndActivoTrue(destinatario)
                .orElseThrow(VerificacionEmailService::codigoInvalido);
        Usuario usuario = bloqueo.bloquear(encontrado.getId());
        if (!usuario.isActivo() || !destinatario.equals(usuario.getEmail())) throw codigoInvalido();
        if (usuario.isEmailVerificado()) throw fallo(usuario, "EMAIL_ALREADY_VERIFIED");

        Verificacion verificacion = verificaciones
                .findFirstByUsuarioIdAndCanalAndDestinatarioOrderByFechaCreacionDescIdDesc(usuario.getId(), CanalVerificacion.EMAIL, usuario.getEmail())
                .orElseThrow(VerificacionEmailService::codigoInvalido);
        Instant ahora = Instant.now();
        if (!destinatario.equals(verificacion.getDestinatario()) || verificacion.getFechaUso() != null)
            throw fallo(usuario, "VERIFICATION_CODE_INVALID");
        if (verificacion.getIntentosFallidos() >= 5)
            throw fallo(usuario, "VERIFICATION_ATTEMPTS_EXCEEDED");
        if (!ahora.isBefore(verificacion.getFechaVencimiento()))
            throw fallo(usuario, "VERIFICATION_CODE_EXPIRED");

        if (!encoder.matches(codigo, verificacion.getCodigoHash())) {
            verificacion.setIntentosFallidos(verificacion.getIntentosFallidos() + 1);
            throw fallo(usuario, verificacion.getIntentosFallidos() >= 5
                    ? "VERIFICATION_ATTEMPTS_EXCEEDED" : "VERIFICATION_CODE_INVALID");
        }
        usuario.setEmailVerificado(true);
        verificacion.setFechaUso(ahora);
        verificaciones.invalidarPorUsuario(usuario.getId(), ahora);
    }


    /**
     * @param email correo recibido
     * @return correo sin espacios y en minúsculas, igual que se guarda en la base
     */
    private static String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** @return error genérico que no revela si el correo existe. */
    private static BadRequestException codigoInvalido() {
        return new BadRequestException("Código inválido, vencido o utilizado");
    }
}
