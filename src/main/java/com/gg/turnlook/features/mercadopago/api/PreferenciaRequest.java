package com.gg.turnlook.features.mercadopago.api;

import com.gg.turnlook.features.pago.Pago;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Cuerpo enviado a la API de Mercado Pago. Solo existe en la capa del adaptador. */
public record PreferenciaRequest(
        /** Ítems a cobrar; el prototipo envía uno por turno. */
        List<Item> items,
        /** Correlación recuperada después en el webhook. */
        @JsonProperty("external_reference") String externalReference,
        /** Endpoint al que Mercado Pago notificará los cambios de estado. */
        @JsonProperty("notification_url") String notificationUrl,
        /** Pagador identificado solo por email, sin datos sensibles. */
        Payer payer,
        /** Metadatos no sensibles para correlacionar la cuenta sandbox de la sucursal. */
        Map<String, String> metadata,
        /** Comisión del marketplace en la unidad monetaria del pago. */
        @JsonProperty("marketplace_fee") BigDecimal marketplaceFee) {

    /** Constructor compatible con preferencias creadas antes de usar cuentas por sucursal. */
    public PreferenciaRequest(List<Item> items, String externalReference, String notificationUrl,
                              Payer payer) {
        this(items, externalReference, notificationUrl, payer, Map.of(), null);
    }

    public PreferenciaRequest(List<Item> items, String externalReference, String notificationUrl,
                              Payer payer, Map<String, String> metadata) {
        this(items, externalReference, notificationUrl, payer, metadata, null);
    }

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
