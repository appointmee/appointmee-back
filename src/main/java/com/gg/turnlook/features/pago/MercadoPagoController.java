package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.payment.PaymentProviderException;
import com.gg.turnlook.features.webhook.PaymentWebhookEventService;
import com.gg.turnlook.features.webhook.WebhookFirmaService;
import com.gg.turnlook.features.webhook.WebhookRecibidoDTO;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoints heredados de cobro y notificación de Mercado Pago.
 *
 * <p>El webhook valida la firma, persiste el evento y responde 200 de inmediato; el
 * estado real se consulta y aplica después desde el outbox (US-PAGO-C04).</p>
 */
@RestController
@RequestMapping("/pagos")
public class MercadoPagoController {

    private final MercadoPagoService mpService;
    private final WebhookFirmaService firmaService;
    private final PaymentWebhookEventService eventosService;

    public MercadoPagoController(MercadoPagoService mpService,
                                 WebhookFirmaService firmaService,
                                 PaymentWebhookEventService eventosService) {
        this.mpService = mpService;
        this.firmaService = firmaService;
        this.eventosService = eventosService;
    }

    /**
     * Inicia el pago de un turno para el cliente autenticado.
     *
     * @param turnoId turno a pagar
     * @param clienteEmail email del cliente autenticado
     * @return enlace de checkout, o 500 si el proveedor no pudo crear el cobro
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @PostMapping("/{turnoId}")
    public ResponseEntity<?> realizarPago(@PathVariable("turnoId") Integer turnoId,
                                          @AuthenticationPrincipal String clienteEmail) {
        try {
            return ResponseEntity.ok().body(mpService.pagar(turnoId, clienteEmail));
        } catch (PaymentProviderException exception) {
            return ResponseEntity.status(500).body("No se pudo iniciar el pago");
        }
    }

    /**
     * Recibe notificaciones firmadas de Mercado Pago. Valida {@code x-signature}, guarda
     * el evento con su clave de idempotencia y encola el procesamiento para el outbox.
     * Nunca cambia estados en el hilo de la petición.
     */
    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String id,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "data.id", required = false) String dataId,
            @RequestHeader(name = "x-signature", required = false) String firma,
            @RequestHeader(name = "x-request-id", required = false) String requestId,
            @RequestHeader(name = "x-event-id", required = false) String eventIdHeader,
            @RequestBody(required = false) Map<String, Object> payload) {

        String evento = firstNonBlank(type, topic, stringValue(payload, "type"));
        String pagoId = firstNonBlank(dataId, id, nestedStringValue(payload, "data", "id"));

        // Fail closed: sin firma válida no se persiste ni se procesa nada.
        if (!firmaService.esValida(firma, requestId, pagoId)) {
            return ResponseEntity.status(401).body("Firma de webhook inválida");
        }

        // Mercado Pago envía avisos de otros tópicos; se aceptan sin trabajo adicional.
        if (evento != null && !"payment".equals(evento)) {
            return ResponseEntity.ok().build();
        }
        if (pagoId == null) {
            return ResponseEntity.ok().build();
        }

        final Long paymentId;
        try {
            paymentId = Long.valueOf(pagoId);
        } catch (NumberFormatException exception) {
            return ResponseEntity.badRequest().body("El identificador de pago no es válido");
        }

        // x-request-id cambia en cada reintento: no sirve como clave de idempotencia.
        // Si el proveedor no envía un event-id estable, se deriva de pago + acción.
        String accion = firstNonBlank(stringValue(payload, "action"), evento);
        String eventId = firstNonBlank(
                eventIdHeader,
                "payment-" + paymentId + "-" + (accion == null ? "update" : accion));
        eventosService.registrar(new WebhookRecibidoDTO(
                eventId,
                evento,
                accion,
                String.valueOf(paymentId),
                hash(payload)));

        return ResponseEntity.ok().body("Aceptado");
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private String stringValue(Map<String, Object> payload, String key) {
        if (payload == null || payload.get(key) == null) {
            return null;
        }
        return payload.get(key).toString();
    }

    private String nestedStringValue(Map<String, Object> payload, String objectKey, String valueKey) {
        if (payload == null || !(payload.get(objectKey) instanceof Map<?, ?> data)
                || data.get(valueKey) == null) {
            return null;
        }
        return data.get(valueKey).toString();
    }

    /** Huella del evento para detectar cambios en reintentos del mismo id. */
    private String hash(Map<String, Object> payload) {
        try {
            byte[] bytes = String.valueOf(payload).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            return null;
        }
    }
}
