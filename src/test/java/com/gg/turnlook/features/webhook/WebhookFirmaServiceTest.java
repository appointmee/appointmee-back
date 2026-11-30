package com.gg.turnlook.features.webhook;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.gg.turnlook.features.mercadopago.MercadoPagoProperties;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Validación de la cabecera x-signature con el manifiesto de Mercado Pago (SCRUM-356). */
class WebhookFirmaServiceTest {

    private static final String SECRETO = "secreto-de-prueba";

    private MercadoPagoProperties properties;
    private WebhookFirmaService service;

    @BeforeEach
    void setUp() {
        properties = mock(MercadoPagoProperties.class);
        when(properties.getWebhookSecret()).thenReturn(SECRETO);
        service = new WebhookFirmaService(properties);
    }

    @Test
    void aceptaUnaFirmaCalculadaConElManifiestoCanonico() {
        String header = firma("987654321", "req-123", "987");

        assertTrue(service.esValida(header, "req-123", "987"));
    }

    @Test
    void normalizaElIdDelPagoDelManifiesto() {
        String header = firma("987654321", "req-123", "987");

        assertTrue(service.esValida(header, "req-123", "987"));
        assertFalse(service.esValida(header, "req-123", "988"));
    }

    @Test
    void rechazaFirmaConSecretDistintoOSinCabecera() {
        String header = firma("987654321", "req-123", "987");
        when(properties.getWebhookSecret()).thenReturn("otro-secreto");

        assertFalse(service.esValida(header, "req-123", "987"));
        assertFalse(service.esValida(null, "req-123", "987"));
        assertFalse(service.esValida("ts=1", "req-123", "987"));
    }

    @Test
    void fallaCerradoSiNoHaySecretoConfigurado() {
        when(properties.getWebhookSecret()).thenReturn("");
        String header = firma("987654321", "req-123", "987");

        assertFalse(service.esValida(header, "req-123", "987"));
    }

    /** Genera la cabecera tal como lo haría el proveedor, sin usar el servicio bajo test. */
    private String firma(String ts, String requestId, String dataId) {
        try {
            String manifesto = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "ts=" + ts + ",v1=" + HexFormat.of().formatHex(
                    mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
