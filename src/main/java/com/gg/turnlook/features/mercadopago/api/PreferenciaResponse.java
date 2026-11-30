package com.gg.turnlook.features.mercadopago.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Respuesta cruda de creación de preferencia; solo existe en la capa del adaptador. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PreferenciaResponse(
        /** Identificador de la preferencia en el proveedor. */
        String id,
        /** URL de checkout que se entrega al cliente. */
        @JsonProperty("init_point") String initPoint,
        /** Estado inicial informado por el proveedor. */
        String status) {
}
