package com.gg.turnlook.features.mercadopago.api;

import com.gg.turnlook.features.pago.Pago;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/** Cuerpo enviado a la API de Mercado Pago. Solo existe en la capa del adaptador. */
public record PreferenciaRequest(
        /** Ítems a cobrar; el prototipo envía uno por turno. */
        List<Item> items,
        /** Correlación recuperada después en el webhook. */
        @JsonProperty("external_reference") String externalReference,
        /** Endpoint al que Mercado Pago notificará los cambios de estado. */
        @JsonProperty("notification_url") String notificationUrl,
        /** Pagador identificado solo por email, sin datos sensibles. */
        Payer payer) {

    /** Ítem de la preferencia enviada al checkout. */
    public record Item(
            /** Título mostrado en el checkout. */
            String title,
            /** Descripción del servicio contratado. */
            String description,
            /** Cantidad; en el flujo actual siempre es uno. */
            Integer quantity,
            /** Moneda ISO del precio. */
            @JsonProperty("currency_id") String currencyId,
            /** Precio unitario. */
            @JsonProperty("unit_price") BigDecimal unitPrice) {
    }

    /** Datos mínimos del pagador: el email del cliente autenticado. */
    public record Payer(String email) {
    }
}
