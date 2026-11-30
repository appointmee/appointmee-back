package com.gg.turnlook.features.mercadopago.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Respuesta cruda de la API de pagos; el adaptador la traduce al dominio. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PagoApiResponse(
        /** Identificador del pago en Mercado Pago. */
        String id,
        /** Estado crudo informado por el proveedor. */
        String status,
        /** Detalle del estado, usado para diagnosticar rechazos. */
        @JsonProperty("status_detail") String statusDetail,
        /** Correlación del cobro; en el contrato heredado identifica el turno. */
        @JsonProperty("external_reference") String externalReference) {
}
