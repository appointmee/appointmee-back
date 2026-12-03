package com.gg.turnlook.features.mercadopago;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Configuración no sensible del flujo OAuth de Mercado Pago. */
@Component
@ConfigurationProperties(prefix = "app.pagos.mercadopago.oauth")
public class MercadoPagoOAuthProperties {

    private String authorizationUrl = "https://auth.mercadopago.com/authorization";
    private String clientId;
    private String redirectUrl = "http://localhost:8080/pagos/mercadopago/oauth/callback";
    private boolean mock = true;

    public String getAuthorizationUrl() {
        return authorizationUrl;
    }

    public void setAuthorizationUrl(String authorizationUrl) {
        this.authorizationUrl = authorizationUrl;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getRedirectUrl() {
        return redirectUrl;
    }

    public void setRedirectUrl(String redirectUrl) {
        this.redirectUrl = redirectUrl;
    }

    public boolean isMock() {
        return mock;
    }

    public void setMock(boolean mock) {
        this.mock = mock;
    }
}
