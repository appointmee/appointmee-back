package com.gg.turnlook.features.webhook;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra los eventos de webhook recibidos (US-PAGO-C04).
 *
 * <p>La uniqueness de {@code (provider, event_id)} es la barrera de idempotencia: un
 * reenvío se responde con 200 pero no vuelve a encolar ni a procesar el evento. El
 * procesamiento real lo hace el outbox de forma asíncrona, para responder rápido.</p>
 */
@Service
@AllArgsConstructor
public class PaymentWebhookEventService {

    /** Proveedor con el que se persisten los eventos. */
    public static final String PROVEEDOR = "MERCADOPAGO";

    private final PaymentWebhookEventRepository repository;

    /**
     * Persiste el evento si es nuevo.
     *
     * @param datos evento normalizado
     * @return {@code true} si se registró; {@code false} si ya existía (reenvío)
     */
    @Transactional
    public boolean registrar(WebhookRecibidoDTO datos) {
        if (repository.existsByProviderAndEventId(PROVEEDOR, datos.eventId())) {
            return false;
        }

        PaymentWebhookEvent evento = new PaymentWebhookEvent();
        evento.setProvider(PROVEEDOR);
        evento.setEventId(limitar(datos.eventId(), 150));
        evento.setTopic(limitar(datos.topic(), 80));
        evento.setAction(limitar(datos.action(), 80));
        evento.setPaymentId(limitar(datos.paymentId(), 100));
        evento.setPayloadHash(limitar(datos.payloadHash(), 64));
        evento.setReceivedAt(LocalDateTime.now());
        evento.setProcessedAt(null);
        evento.setAttempts(0);

        try {
            // saveAndFlush hace fallar la constraint dentro de esta transacción.
            repository.saveAndFlush(evento);
            return true;
        } catch (DataIntegrityViolationException ex) {
            // Dos reenvíos simultáneos: el perdedor también se considera duplicado.
            return false;
        }
    }

    private String limitar(String valor, int longitud) {
        if (valor == null) {
            return null;
        }
        return valor.length() <= longitud ? valor : valor.substring(0, longitud);
    }
}
