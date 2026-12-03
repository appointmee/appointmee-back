package com.gg.turnlook.features.webhook;

import com.gg.turnlook.features.pago.MercadoPagoService;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outbox de webhooks (US-PAGO-C04): procesa en segundo plano los eventos ya persistidos.
 *
 * <p>El endpoint sólo valida, persiste y responde 200; este worker consulta el estado real
 * al proveedor con {@link MercadoPagoService#procesarWebhook(Long)}. Ese servicio es el
 * único lugar que decide el cambio de estado, por lo que un aviso falso o atrasado nunca
 * prevalece sobre la API. Los reintentos son limitados y quedan auditados en el evento.</p>
 */
@Service
@AllArgsConstructor
public class WebhookOutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(WebhookOutboxProcessor.class);
    /** Máximo de intentos antes de dejar el evento como fallido definitivo. */
    public static final int MAX_INTENTOS = 5;

    private final PaymentWebhookEventRepository repository;
    private final MercadoPagoService mercadoPagoService;

    /**
     * Drena la cola pendiente. El scheduler está habilitado en la aplicación; el delay
     * es configurable para los tests.
     */
    @Scheduled(fixedDelayString = "${app.pagos.webhook.poll-ms:2000}")
    public void procesarPendientes() {
        List<PaymentWebhookEvent> pendientes = repository
                .findTop20ByProcessedAtIsNullAndAttemptsLessThanOrderByReceivedAtAsc(MAX_INTENTOS);
        for (PaymentWebhookEvent evento : pendientes) {
            procesar(evento);
        }
    }

    /** Procesa un evento de forma aislada: un fallo no detiene la cola. */
    @Transactional
    public void procesar(PaymentWebhookEvent evento) {
        if (evento.getPaymentId() == null || evento.getPaymentId().isBlank()) {
            fallo(evento, "El evento no informa un id de pago");
            return;
        }
        try {
            mercadoPagoService.procesarWebhook(Long.valueOf(evento.getPaymentId()));
            evento.setProcessedAt(LocalDateTime.now());
            evento.setLastError(null);
            repository.save(evento);
        } catch (RuntimeException ex) {
            // Sólo se persiste la clase y un mensaje acotado: nunca secretos ni payloads.
            log.warn("No se pudo procesar el webhook {}: {}", evento.getEventId(),
                    ex.getClass().getSimpleName());
            fallo(evento, ex.getMessage());
        }
    }

    private void fallo(PaymentWebhookEvent evento, String mensaje) {
        evento.setAttempts(evento.getAttempts() + 1);
        String detalle = mensaje == null ? "Error sin detalle" : mensaje;
        evento.setLastError(detalle.length() <= 500 ? detalle : detalle.substring(0, 500));
        if (evento.getAttempts() >= MAX_INTENTOS) {
            evento.setProcessedAt(LocalDateTime.now());
        }
        repository.save(evento);
    }
}
