package com.gg.turnlook.features.webhook;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Consultas de deduplicación de notificaciones recibidas del proveedor. */
public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, Long> {

    /**
     * Indica si el evento ya fue recibido; evita procesar reintentos del proveedor.
     *
     * @param provider nombre del proveedor
     * @param eventId identificador del evento en el proveedor
     * @return {@code true} si la tupla ya existe
     */
    boolean existsByProviderAndEventId(String provider, String eventId);

    /**
     * Recupera un evento por su clave de idempotencia compuesta.
     *
     * @param provider nombre del proveedor
     * @param eventId identificador del evento en el proveedor
     * @return el evento, si existe
     */
    Optional<PaymentWebhookEvent> findByProviderAndEventId(String provider, String eventId);
}
