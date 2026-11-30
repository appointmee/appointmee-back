package com.gg.turnlook.features.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

/** Registro idempotente de eventos de webhook (SCRUM-356). */
class PaymentWebhookEventServiceTest {

    private PaymentWebhookEventRepository repository;
    private PaymentWebhookEventService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaymentWebhookEventRepository.class);
        service = new PaymentWebhookEventService(repository);
    }

    @Test
    void persisteUnEventoNuevoConLaClaveProviderEventId() {
        WebhookRecibidoDTO datos = new WebhookRecibidoDTO(
                "req-123", "payment", "payment.updated", "987", "hash");

        assertTrue(service.registrar(datos));

        ArgumentCaptor<PaymentWebhookEvent> captor =
                ArgumentCaptor.forClass(PaymentWebhookEvent.class);
        verify(repository).saveAndFlush(captor.capture());
        PaymentWebhookEvent guardado = captor.getValue();
        assertEquals("MERCADOPAGO", guardado.getProvider());
        assertEquals("req-123", guardado.getEventId());
        assertEquals("987", guardado.getPaymentId());
        assertEquals(0, guardado.getAttempts());
    }

    @Test
    void unReenvioNoVuelveAPersistir() {
        when(repository.existsByProviderAndEventId("MERCADOPAGO", "req-123")).thenReturn(true);

        boolean registrado = service.registrar(new WebhookRecibidoDTO(
                "req-123", "payment", "payment.updated", "987", "hash"));

        assertFalse(registrado);
        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void dosReenviosSimultaneosSeDeduplicanPorLaConstraint() {
        when(repository.saveAndFlush(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new DataIntegrityViolationException("uk_webhook_event_proveedor"));

        boolean registrado = service.registrar(new WebhookRecibidoDTO(
                "req-123", "payment", "payment.updated", "987", "hash"));

        assertFalse(registrado);
    }
}
