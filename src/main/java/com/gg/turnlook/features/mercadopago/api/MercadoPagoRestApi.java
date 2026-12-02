package com.gg.turnlook.features.mercadopago.api;

import com.gg.turnlook.features.mercadopago.MercadoPagoProperties;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Implementación REST. Todas las escrituras llevan X-Idempotency-Key. */
@Component
@ConditionalOnProperty(name = "app.pagos.mercadopago.mock", havingValue = "false")
public class MercadoPagoRestApi implements MercadoPagoApi {

    private final RestClient client;

    /**
     * Construye el cliente con la URL base configurada.
     *
     * @param properties propiedades del adaptador
     */
    @Autowired
    public MercadoPagoRestApi(MercadoPagoProperties properties) {
        this(RestClient.builder().baseUrl(properties.getApiUrl()).build());
    }

    /**
     * Constructor usado por los tests para inyectar un {@code RestClient} simulado.
     *
     * @param client cliente HTTP ya configurado
     */
    MercadoPagoRestApi(RestClient client) {
        this.client = client;
    }

    /**
     * Publica la preferencia con autorización Bearer y clave de idempotencia.
     *
     * @param request cuerpo de la preferencia
     * @param accessToken token de aplicación
     * @param idempotencyKey clave enviada en la cabecera {@code X-Idempotency-Key}
     * @return respuesta del proveedor con {@code init_point}
     */
    @Override
    public PreferenciaResponse crearPreferencia(PreferenciaRequest request, String accessToken,
                                                String idempotencyKey) {
        return client.post()
                .uri("/checkout/preferences")
                .header("Authorization", "Bearer " + accessToken)
                .header("X-Idempotency-Key", idempotencyKey)
                .body(request)
                .retrieve()
                .body(PreferenciaResponse.class);
    }

    /**
     * Consulta un pago por su ID con autorización Bearer.
     *
     * @param paymentId identificador del pago en el proveedor
     * @param accessToken token de aplicación
     * @return respuesta cruda del proveedor
     */
    @Override
    public PagoApiResponse obtenerPago(String paymentId, String accessToken) {
        return client.get()
                .uri("/v1/payments/{id}", paymentId)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(PagoApiResponse.class);
    }
}
