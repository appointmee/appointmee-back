package com.gg.turnlook.features.pago;

import com.gg.turnlook.features.payment.PaymentProviderException;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;




/**
 * Endpoints heredados de cobro y notificación de Mercado Pago.
 *
 * <p>Conviven con la API de consulta/liquidación de {@link PagoController}: este controlador
 * inicia el checkout y recibe los avisos del proveedor, sin exponer credenciales ni
 * interpretar directamente el SDK.</p>
 */
@RestController
@RequestMapping("/pagos")
public class MercadoPagoController {


    private final MercadoPagoService mpService;


    /**
     * @param mpService servicio que aplica el puerto de dominio de cobro
     */
    public MercadoPagoController(MercadoPagoService mpService) {
        this.mpService = mpService;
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
     * Recibe notificaciones de Mercado Pago en formato actual (query o JSON) o heredado.
     *
     * <p>Se responde 200 a los avisos que no son de pago o que no traen ID para que el
     * proveedor no los reintente indefinidamente; el evento en sí no se persiste en este
     * contrato, aunque la deduplicación está modelada en {@code PaymentWebhookEvent}.</p>
     *
     * @param topic tópico del formato heredado
     * @param id identificador del formato heredado
     * @param type tipo de evento del formato actual
     * @param dataId identificador del pago del formato actual
     * @param payload cuerpo JSON opcional con los mismos datos
     * @return mensaje de resultado del procesamiento, o 400 si el ID no es numérico
     */
    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String id,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "data.id", required = false) String dataId,
            @RequestBody(required = false) Map<String, Object> payload) {

        String evento = firstNonBlank(type, topic, stringValue(payload, "type"));
        String pagoId = firstNonBlank(dataId, id, nestedStringValue(payload, "data", "id"));

        // Mercado Pago envía también notificaciones de tópicos que no son pagos.
        if (evento != null && !"payment".equals(evento)) {
            return ResponseEntity.ok().build();
        }

        // Sin ID no hay nada que consultar. Se responde 200 para no reintentar avisos vacíos.
        if (pagoId == null) {
            return ResponseEntity.ok().build();
        }

        final Long paymentId;
        try {
            paymentId = Long.valueOf(pagoId);
        } catch (NumberFormatException exception) {
            return ResponseEntity.badRequest().body("El identificador de pago no es válido");
        }

        try {
            return ResponseEntity.ok().body(mpService.procesarWebhook(paymentId));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(exception.getMessage());
        }
    }

    /**
     * Devuelve el primer valor no nulo ni vacío, para aceptar varios formatos de notificación.
     *
     * @param values valores candidatos en orden de preferencia
     * @return el primer valor útil, o {@code null} si no hay ninguno
     */
    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /**
     * Lee una clave simple del cuerpo JSON sin asumir que el payload está presente.
     *
     * @param payload cuerpo de la notificación, puede ser {@code null}
     * @param key clave a leer
     * @return valor como texto, o {@code null} si falta
     */
    private String stringValue(Map<String, Object> payload, String key) {
        if (payload == null || payload.get(key) == null) {
            return null;
        }
        return payload.get(key).toString();
    }

    /**
     * Lee una clave anidada del cuerpo JSON, por ejemplo {@code data.id}.
     *
     * @param payload cuerpo de la notificación, puede ser {@code null}
     * @param objectKey clave del objeto contenedor
     * @param valueKey clave dentro del objeto contenedor
     * @return valor como texto, o {@code null} si falta o no es un objeto
     */
    private String nestedStringValue(Map<String, Object> payload, String objectKey, String valueKey) {
        if (payload == null || !(payload.get(objectKey) instanceof Map<?, ?> data)
                || data.get(valueKey) == null) {
            return null;
        }
        return data.get(valueKey).toString();
    }


}
