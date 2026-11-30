package com.gg.turnlook.features.mercadopago;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Configuración del adaptador. El token nunca se expone al frontend. */
@Component
@ConfigurationProperties(prefix = "app.pagos.mercadopago")
public class MercadoPagoProperties {

    /** Base de la API REST; se inyecta en el {@code RestClient}. */
    private String apiUrl = "https://api.mercadopago.com";
    /** URL que Mercado Pago llama en cada cambio de estado del pago. */
    private String notificationUrl = "http://localhost:8080/pagos/webhook";
    /** Token de aplicación, usado solo en las peticiones HTTP del adaptador. */
    private String accessToken;

    /** Secreto de la app para validar la cabecera x-signature de los webhooks. */
    private String webhookSecret;

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public void setApiUrl(String apiUrl) {
        this.apiUrl = apiUrl;
    }

    public String getNotificationUrl() {
        return notificationUrl;
    }

    public void setNotificationUrl(String notificationUrl) {
        this.notificationUrl = notificationUrl;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }
}
