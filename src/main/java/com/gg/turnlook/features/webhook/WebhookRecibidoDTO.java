package com.gg.turnlook.features.webhook;

/** Datos normalizados de una notificación recibida, ya validada la firma. */
public record WebhookRecibidoDTO(
        String eventId,
        String topic,
        String action,
        String paymentId,
        String payloadHash) {
}
