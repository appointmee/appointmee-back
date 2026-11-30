package com.gg.turnlook.features.pago;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gg.turnlook.features.webhook.PaymentWebhookEventService;
import com.gg.turnlook.features.webhook.WebhookFirmaService;
import com.gg.turnlook.features.webhook.WebhookRecibidoDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Contrato HTTP del checkout y del webhook firmado con outbox (SCRUM-356). */
class MercadoPagoControllerTest {

    private MercadoPagoService service;
    private WebhookFirmaService firmaService;
    private PaymentWebhookEventService eventosService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(MercadoPagoService.class);
        firmaService = mock(WebhookFirmaService.class);
        eventosService = mock(PaymentWebhookEventService.class);
        when(firmaService.esValida(any(), any(), any())).thenReturn(true);

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new MercadoPagoController(service, firmaService, eventosService))
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
                    }

                    @Override
                    public Object resolveArgument(MethodParameter parameter,
                                                  ModelAndViewContainer mavContainer,
                                                  NativeWebRequest webRequest,
                                                  WebDataBinderFactory binderFactory) {
                        return "cliente@example.com";
                    }
                })
                .build();
    }

    @Test
    void recibeFormatoActualEnCuerpoYEncolaSinProcesarEnLaPeticion() throws Exception {
        mockMvc.perform(post("/pagos/webhook")
                        .header("x-signature", "ts=1,v1=abc")
                        .contentType("application/json")
                        .content("""
                                {"type":"payment","action":"payment.updated","data":{"id":"987"}}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("Aceptado"));

        ArgumentCaptor<WebhookRecibidoDTO> captor = ArgumentCaptor.forClass(WebhookRecibidoDTO.class);
        verify(eventosService).registrar(captor.capture());
        assertEquals("payment", captor.getValue().topic());
        assertEquals("payment.updated", captor.getValue().action());
        assertEquals("987", captor.getValue().paymentId());
        verify(service, never()).procesarWebhook(anyLong());
    }

    @Test
    void endpointDeInicioDePagoEntregaElLinkAlCliente() throws Exception {
        when(service.pagar(123, "cliente@example.com"))
                .thenReturn("https://checkout.example.test/preference");

        mockMvc.perform(post("/pagos/123"))
                .andExpect(status().isOk())
                .andExpect(content().string("https://checkout.example.test/preference"));

        verify(service).pagar(123, "cliente@example.com");
    }

    @Test
    void recibeFormatoActualEnQueryString() throws Exception {
        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=987")
                        .header("x-signature", "ts=1,v1=abc"))
                .andExpect(status().isOk())
                .andExpect(content().string("Aceptado"));

        verify(eventosService).registrar(any(WebhookRecibidoDTO.class));
    }

    @Test
    void conservaCompatibilidadConFormatoAnterior() throws Exception {
        mockMvc.perform(post("/pagos/webhook?topic=payment&id=987")
                        .header("x-signature", "ts=1,v1=abc"))
                .andExpect(status().isOk())
                .andExpect(content().string("Aceptado"));

        verify(eventosService).registrar(any(WebhookRecibidoDTO.class));
    }

    @Test
    void firmaInvalidaDevuelve401YSinPersistir() throws Exception {
        when(firmaService.esValida(any(), any(), any())).thenReturn(false);

        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=987")
                        .header("x-signature", "ts=1,v1=invalida"))
                .andExpect(status().isUnauthorized());

        verify(eventosService, never()).registrar(any());
        verify(service, never()).procesarWebhook(anyLong());
    }

    @Test
    void eventoRepetidoSeResponde200SinDuplicar() throws Exception {
        when(eventosService.registrar(any(WebhookRecibidoDTO.class))).thenReturn(false);

        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=987")
                        .header("x-signature", "ts=1,v1=abc"))
                .andExpect(status().isOk())
                .andExpect(content().string("Aceptado"));

        verify(eventosService).registrar(any(WebhookRecibidoDTO.class));
    }

    @Test
    void reintentosConDistintoRequestIdUsanLaMismaClaveDeIdempotencia() throws Exception {
        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=987")
                        .header("x-signature", "ts=1,v1=abc")
                        .header("x-request-id", "req-1"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=987")
                        .header("x-signature", "ts=1,v1=abc")
                        .header("x-request-id", "req-2"))
                .andExpect(status().isOk());

        ArgumentCaptor<WebhookRecibidoDTO> captor = ArgumentCaptor.forClass(WebhookRecibidoDTO.class);
        verify(eventosService, org.mockito.Mockito.times(2)).registrar(captor.capture());
        assertEquals("payment-987-payment", captor.getAllValues().get(0).eventId());
        assertEquals(captor.getAllValues().get(0).eventId(), captor.getAllValues().get(1).eventId());
    }

    @Test
    void ignoraEventosQueNoSonPagos() throws Exception {
        mockMvc.perform(post("/pagos/webhook?type=merchant_order&data.id=987")
                        .header("x-signature", "ts=1,v1=abc"))
                .andExpect(status().isOk());

        verify(eventosService, never()).registrar(any());
        verify(service, never()).procesarWebhook(anyLong());
    }

    @Test
    void rechazaIdsDePagoNoNumericos() throws Exception {
        mockMvc.perform(post("/pagos/webhook?type=payment&data.id=abc")
                        .header("x-signature", "ts=1,v1=abc"))
                .andExpect(status().isBadRequest());

        verify(eventosService, never()).registrar(any());
        verify(service, never()).procesarWebhook(anyLong());
    }
}
