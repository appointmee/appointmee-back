package com.gg.turnlook.features.mercadopago.api;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Estado controlable del proveedor Mercado Pago simulado. */
@Component
@ConfigurationProperties(prefix = "app.pagos.mercadopago.simulation")
public class MercadoPagoSimulationProperties {

    private String status = "pending";
    private String statusDetail = "pending_waiting_payment";

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getStatusDetail() {
        return statusDetail;
    }

    public void setStatusDetail(String statusDetail) {
        this.statusDetail = statusDetail;
    }
}
