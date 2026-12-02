package com.gg.turnlook.config;

import com.gg.turnlook.features.mercadopago.MercadoPagoOAuthProperties;
import com.gg.turnlook.features.mercadopago.MercadoPagoProperties;
import com.gg.turnlook.features.notificacion.WebPushProperties;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Impide iniciar una instancia productiva incompleta. En desarrollo y tests se
 * conserva el sandbox, pero producción no puede arrancar con integraciones mock.
 */
@Component
@ConditionalOnProperty(name = "app.integrations.required", havingValue = "true")
public class RequiredIntegrationsGuard {

    private final MercadoPagoProperties mercadoPago;
    private final MercadoPagoOAuthProperties oauth;
    private final WebPushProperties webPush;
    private final boolean redisEnabled;
    private final boolean mercadoPagoMock;
    private final boolean payoutMock;

    public RequiredIntegrationsGuard(
            MercadoPagoProperties mercadoPago,
            MercadoPagoOAuthProperties oauth,
            WebPushProperties webPush,
            @Value("${app.realtime.redis.enabled:false}") boolean redisEnabled,
            @Value("${app.pagos.mercadopago.mock:true}") boolean mercadoPagoMock,
            @Value("${app.pagos.payout.mock:true}") boolean payoutMock) {
        this.mercadoPago = mercadoPago;
        this.oauth = oauth;
        this.webPush = webPush;
        this.redisEnabled = redisEnabled;
        this.mercadoPagoMock = mercadoPagoMock;
        this.payoutMock = payoutMock;
        validar();
    }

    private void validar() {
        List<String> faltantes = new ArrayList<>();
        if (!redisEnabled) faltantes.add("REALTIME_REDIS_ENABLED=true");
        if (!webPush.isEnabled() || blank(webPush.getPublicKey())
                || blank(webPush.getPrivateKey())) {
            faltantes.add("WEBPUSH_ENABLED=true y claves VAPID");
        }
        if (mercadoPagoMock) faltantes.add("MP_MOCK=false");
        if (payoutMock) faltantes.add("PAYOUT_MOCK=false");
        if (oauth.isMock() || blank(oauth.getClientId())) {
            faltantes.add("MP_OAUTH_MOCK=false y MP_OAUTH_CLIENT_ID");
        }
        requireHttps("MP_OAUTH_REDIRECT_URL", oauth.getRedirectUrl(), faltantes);
        requireHttps("MP_NOTIFICATION_URL", mercadoPago.getNotificationUrl(), faltantes);
        if (blank(mercadoPago.getAccessToken())) faltantes.add("MP_ACCESS_TOKEN");
        if (blank(mercadoPago.getWebhookSecret())) faltantes.add("MP_WEBHOOK_SECRET");
        if (!faltantes.isEmpty()) {
            throw new IllegalStateException(
                    "INTEGRATIONS_REQUIRED=true pero faltan integraciones productivas: "
                            + String.join(", ", faltantes));
        }
    }

    private void requireHttps(String name, String value, List<String> faltantes) {
        try {
            if (blank(value) || !"https".equalsIgnoreCase(URI.create(value).getScheme())) {
                faltantes.add(name + " debe usar HTTPS");
            }
        } catch (IllegalArgumentException error) {
            faltantes.add(name + " no es una URL válida");
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
