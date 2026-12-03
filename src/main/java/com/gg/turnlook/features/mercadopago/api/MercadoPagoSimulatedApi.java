package com.gg.turnlook.features.mercadopago.api;

import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Proveedor en memoria para desarrollo y pruebas sandbox.
 *
 * <p>No realiza llamadas de red ni mueve dinero. El estado inicial configurable permite
 * probar checkout pendiente, aprobado o rechazado sin credenciales externas.</p>
 */
@Component
@ConditionalOnProperty(name = "app.pagos.mercadopago.mock", havingValue = "true",
        matchIfMissing = true)
public class MercadoPagoSimulatedApi implements MercadoPagoApi {

    private final MercadoPagoSimulationProperties properties;
    private final Map<String, PagoApiResponse> pagos = new ConcurrentHashMap<>();

    public MercadoPagoSimulatedApi(MercadoPagoSimulationProperties properties) {
        this.properties = properties;
    }

    @Override
    public PreferenciaResponse crearPreferencia(PreferenciaRequest request, String accessToken,
                                                String idempotencyKey) {
        String id = "sandbox-pref-" + UUID.nameUUIDFromBytes(
                idempotencyKey.getBytes(StandardCharsets.UTF_8)).toString();
        pagos.putIfAbsent(id, new PagoApiResponse(id, properties.getStatus(),
                properties.getStatusDetail(), request.externalReference()));
        return new PreferenciaResponse(id, "http://localhost:4200/pago/sandbox/" + id,
                properties.getStatus());
    }

    @Override
    public PagoApiResponse obtenerPago(String paymentId, String accessToken) {
        return pagos.getOrDefault(paymentId,
                new PagoApiResponse(paymentId, "pending", "pending_waiting_payment", null));
    }
}
