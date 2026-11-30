package com.gg.turnlook.features.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Evento recibido del proveedor. La clave (provider, event_id) garantiza idempotencia. */
@Entity
@Table(name = "payment_webhook_events", uniqueConstraints =
        @UniqueConstraint(name = "uk_webhook_event_proveedor", columnNames = {"provider", "event_id"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Proveedor que envió la notificación, por ejemplo {@code MERCADOPAGO}. */
    @Column(nullable = false, length = 30)
    private String provider;

    /** Identificador del evento en el proveedor; con {@code provider} forma la clave única. */
    @Column(name = "event_id", nullable = false, length = 150)
    private String eventId;

    /** Tópico informado por el proveedor, cuando la notificación lo incluye. */
    @Column(length = 80)
    private String topic;

    /** Acción asociada al tópico, por ejemplo {@code payment.updated}. */
    @Column(length = 80)
    private String action;

    /** Identificador del pago en el proveedor; se procesa de forma asíncrona desde el outbox. */
    @Column(name = "payment_id", length = 100)
    private String paymentId;

    /** Huella del cuerpo recibido; permite detectar cambios en reintentos del mismo evento. */
    @Column(name = "payload_hash", length = 64)
    private String payloadHash;

    /** Recepción del aviso, fijada por el ciclo de vida si no se informa. */
    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;

    /** Procesamiento correcto; queda nulo mientras el evento esté pendiente. */
    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    /** Intentos de procesamiento, para limitar reintentos. */
    @Column(nullable = false)
    private int attempts = 0;

    /** Último error de procesamiento, acotado para no persistir cargas grandes. */
    @Column(name = "last_error", length = 500)
    private String lastError;

    /** Asigna la fecha de recepción si el llamador no la aportó al persistir. */
    @jakarta.persistence.PrePersist
    void alCrear() {
        if (receivedAt == null) {
            receivedAt = LocalDateTime.now();
        }
    }
}
