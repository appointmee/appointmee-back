package com.gg.turnlook.features.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.pago.MercadoPagoService;
import com.gg.turnlook.features.payment.PaymentProviderException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Procesamiento asíncrono y reintentos del outbox de webhooks (SCRUM-356). */
class WebhookOutboxProcessorTest {

    private PaymentWebhookEventRepository repository;
    private MercadoPagoService mercadoPagoService;
    private WebhookOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        repository = mock(PaymentWebhookEventRepository.class);
        mercadoPagoService = mock(MercadoPagoService.class);
        processor = new WebhookOutboxProcessor(repository, mercadoPagoService);
    }

    @Test
    void procesaConsultandoSiempreLaApiYMarcaElEvento() {
        PaymentWebhookEvent evento = evento(0);
        when(repository.findTop20ByProcessedAtIsNullAndAttemptsLessThanOrderByReceivedAtAsc(
                WebhookOutboxProcessor.MAX_INTENTOS)).thenReturn(List.of(evento));

        processor.procesarPendientes();

        verify(mercadoPagoService).procesarWebhook(987L);
        ArgumentCaptor<PaymentWebhookEvent> captor =
                ArgumentCaptor.forClass(PaymentWebhookEvent.class);
        verify(repository).save(captor.capture());
        assertNotNull(captor.getValue().getProcessedAt());
        assertNull(captor.getValue().getLastError());
    }

    @Test
    void unFalloDelProveedorDejaElEventoPendienteParaReintentar() {
        PaymentWebhookEvent evento = evento(0);
        doThrow(new PaymentProviderException("api caída", new RuntimeException()))
                .when(mercadoPagoService).procesarWebhook(987L);

        processor.procesar(evento);

        assertEquals(1, evento.getAttempts());
        assertNull(evento.getProcessedAt());
        assertTrue(evento.getLastError().contains("api caída"));
    }

    @Test
    void trasElMaximoDeIntentosElEventoSeCierraConError() {
        PaymentWebhookEvent evento = evento(WebhookOutboxProcessor.MAX_INTENTOS - 1);
        doThrow(new RuntimeException("fallo permanente"))
                .when(mercadoPagoService).procesarWebhook(987L);

        processor.procesar(evento);

        assertEquals(WebhookOutboxProcessor.MAX_INTENTOS, evento.getAttempts());
        assertNotNull(evento.getProcessedAt());
    }

    @Test
    void unEventoSinPaymentIdNoLlamaAlProveedor() {
        PaymentWebhookEvent evento = evento(0);
        evento.setPaymentId(null);

        processor.procesar(evento);

        verify(mercadoPagoService, never()).procesarWebhook(any());
        assertEquals(1, evento.getAttempts());
    }

    private PaymentWebhookEvent evento(int intentos) {
        when(repository.findTop20ByProcessedAtIsNullAndAttemptsLessThanOrderByReceivedAtAsc(
                WebhookOutboxProcessor.MAX_INTENTOS))
                .thenReturn(List.of());
        PaymentWebhookEvent evento = new PaymentWebhookEvent();
        evento.setId(1L);
        evento.setProvider("MERCADOPAGO");
        evento.setEventId("req-123");
        evento.setTopic("payment");
        evento.setPaymentId("987");
        evento.setReceivedAt(LocalDateTime.now());
        evento.setAttempts(intentos);
        return evento;
    }
}
