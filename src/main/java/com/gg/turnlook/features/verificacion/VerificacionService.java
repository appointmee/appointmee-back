package com.gg.turnlook.features.verificacion;

import com.gg.turnlook.features.verificacion.dto.SolicitarCodigoRequest;
import com.gg.turnlook.features.verificacion.dto.VerificarCodigoRequest;
import com.gg.turnlook.features.verificacion.enums.CanalVerificacion;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Verificación genérica por destinatario, independiente del usuario: emite un
 * código por email o WhatsApp y lo valida contra el último registro vigente del
 * par canal/destinatario. La activación del email de una cuenta usa
 * {@link VerificacionEmailService}, que sí vincula el código al usuario.
 */
@Service
@RequiredArgsConstructor
public class VerificacionService

{

    private final VerificacionRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();
    private final List<CanalEnvioService> canales;


    /**
     * Genera un código de seis dígitos, guarda su hash y lo envía por el canal
     * indicado. Respeta un minuto de espera entre solicitudes al destinatario.
     *
     * @param request canal, destinatario y datos de la solicitud
     * @throws ResponseStatusException con 429 si se solicita antes del minuto
     * @throws IllegalArgumentException si el canal o el destinatario no son válidos
     */
    public void solicitarCodigo(SolicitarCodigoRequest request){

        validarDestinatario(request.canal(), request.destinatario());

        Instant ahora = Instant.now();

        repository
                .findFirstByCanalAndDestinatarioOrderByFechaCreacionDesc(
                        request.canal(),
                        request.destinatario())
                .ifPresent(ultima -> {
                    Instant proximoEnvio = ultima.getFechaCreacion()
                            .plusSeconds(60);

                    if (ahora.isBefore(proximoEnvio)) {
                        throw new ResponseStatusException(
                                HttpStatus.TOO_MANY_REQUESTS,
                                "Debés esperar un minuto antes de solicitar otro código");
                    }
                });

        CanalEnvioService canal = obtenerCanal(request.canal());
        String codigo = generarCodigo();
        String hash = passwordEncoder.encode(codigo);


        Verificacion verificacion = Verificacion.builder()
                .canal(request.canal())
                .destinatario(request.destinatario())
                .codigoHash(passwordEncoder.encode(codigo))
                .fechaCreacion(Instant.now())
                .fechaVencimiento(Instant.now().plusSeconds(300))
                .intentosFallidos(0)
                .build();

        repository.save(verificacion);

        canal.enviarCodigo(request.destinatario(), codigo);



    }

    /**
     * Comprueba el código contra el registro más reciente del destinatario:
     * rechaza códigos usados, vencidos o con cinco intentos fallidos y
     * contabiliza los intentos incorrectos.
     *
     * @param request canal, destinatario y código a validar
     * @throws IllegalArgumentException si el código o sus datos no son válidos
     */
    public void verificarCodigo(VerificarCodigoRequest request) {
        validarDestinatario(request.canal(), request.destinatario());

        Verificacion verificacion = repository
                .findFirstByCanalAndDestinatarioOrderByFechaCreacionDesc(
                        request.canal(),
                        request.destinatario())
                .orElseThrow(() ->
                        new IllegalArgumentException("Código inválido"));

        if (verificacion.getFechaUso() != null) {
            throw new IllegalArgumentException("El código ya fue utilizado");
        }

        if (!Instant.now().isBefore(verificacion.getFechaVencimiento())) {
            throw new IllegalArgumentException("El código venció");
        }

        if (verificacion.getIntentosFallidos() >= 5) {
            throw new IllegalArgumentException("Superaste los intentos permitidos");
        }

        if (!passwordEncoder.matches(
                request.codigo(), verificacion.getCodigoHash())) {

            verificacion.setIntentosFallidos(
                    verificacion.getIntentosFallidos() + 1);

            repository.save(verificacion);

            throw new IllegalArgumentException("Código inválido");
        }

        verificacion.setFechaUso(Instant.now());
        repository.save(verificacion);
    }


    /** @return un código de seis dígitos, con ceros a la izquierda. */
    private String generarCodigo() {
        return String.format(
                Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }
    /**
     * Valida el canal y el formato del destinatario: email para EMAIL y número
     * E.164 (con "+") para WHATSAPP.
     *
     * @param canal canal elegido
     * @param destinatario valor a enviar
     * @throws IllegalArgumentException si falta algún dato o el formato no coincide
     */
    private void validarDestinatario(
            CanalVerificacion canal,
            String destinatario) {

        if (canal == null) {
            throw new IllegalArgumentException("El canal es obligatorio");
        }

        if (destinatario == null || destinatario.isBlank()) {
            throw new IllegalArgumentException("El destinatario es obligatorio");
        }

        switch (canal) {
            case EMAIL -> {
                if (!destinatario.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                    throw new IllegalArgumentException("Email inválido");
                }
            }

            case WHATSAPP -> {
                if (!destinatario.matches("^\\+[1-9]\\d{1,14}$")) {
                    throw new IllegalArgumentException(
                            "Usá un teléfono internacional, por ejemplo +5491112345678");
                }
            }

            default -> throw new IllegalArgumentException(
                    "No hay validación para este canal");
        }
    }

    /**
     * @param canal canal solicitado
     * @return el bean que implementa el envío por ese canal
     * @throws IllegalArgumentException si no hay proveedor para el canal
     */
    private CanalEnvioService obtenerCanal(CanalVerificacion canal) {
        return canales.stream()
                .filter(servicio -> servicio.getCanal() == canal)
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException("Canal no disponible"));
    }
}

