package com.gg.turnlook.features.observabilidad;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.gg.turnlook.features.observabilidad.dto.NotFoundEventDTO;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;

/** Registra las rutas no encontradas del frontend como eventos JSON en los logs. */
@RestController
@RequestMapping("/observabilidad")
@CrossOrigin(origins = "*")
public class ObservabilidadController {

    private static final Logger logger = LoggerFactory.getLogger(ObservabilidadController.class);
    private final ObjectMapper objectMapper;

    /**
     * @param objectMapper serializador del evento a una única línea JSON
     */
    public ObservabilidadController(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Valida el evento, limpia el referrer y escribe el registro en el log.
     * Un fallo de serialización se registra como warning y no altera la
     * respuesta al cliente.
     *
     * @param event ruta no encontrada y referrer informados por el frontend
     * @return 202 Accepted sin cuerpo
     */
    @PostMapping("/404")
    public ResponseEntity<Void> registrar404(@Valid @RequestBody NotFoundEventDTO event) {
        String referrer = limpiarReferrer(event.referrer());
        var logEvent = new NotFoundLogEvent(
                "client_route_not_found",
                event.path(),
                referrer,
                Instant.now().toString()
        );

        try {
            // Una línea JSON facilita su búsqueda y retención en los logs del hosting.
            logger.info("{}", objectMapper.writeValueAsString(logEvent));
        } catch (JacksonException exception) {
            logger.warn("No se pudo serializar un evento de ruta 404", exception);
        }

        return ResponseEntity.accepted().build();
    }

    /**
     * Conserva solo esquema, host, puerto y ruta del referrer, descartando
     * consultas y fragmentos para no registrar datos sensibles del usuario.
     *
     * @param referrer referrer recibido, o null
     * @return referrer saneado, o null si no es una URL absoluta válida
     */
    private String limpiarReferrer(String referrer) {
        if (referrer == null || referrer.isBlank()) {
            return null;
        }

        try {
            URI uri = URI.create(referrer);
            if (!uri.isAbsolute() || uri.getHost() == null) {
                return null;
            }
            return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), null, null)
                    .toString();
        } catch (Exception exception) {
            return null;
        }
    }

    /** Estructura serializada en el log: tipo de evento, ruta, referrer e instante. */
    private record NotFoundLogEvent(String event, String path, String referrer, String observedAt) {
    }
}
