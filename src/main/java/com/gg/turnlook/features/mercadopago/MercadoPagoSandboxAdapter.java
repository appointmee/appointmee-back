package com.gg.turnlook.features.mercadopago;

import com.gg.turnlook.features.mercadopago.api.MercadoPagoApi;
import com.gg.turnlook.features.mercadopago.api.PagoApiResponse;
import com.gg.turnlook.features.mercadopago.api.PreferenciaRequest;
import com.gg.turnlook.features.mercadopago.api.PreferenciaResponse;
import com.gg.turnlook.features.pago.Pago;
import com.gg.turnlook.features.pago.PaymentConfiguration;
import com.gg.turnlook.features.pago.PaymentConfigurationRepository;
import com.gg.turnlook.features.pago.PaymentEnvironment;
import com.gg.turnlook.features.payment.PaymentGateway;
import com.gg.turnlook.features.payment.PaymentProviderException;
import com.gg.turnlook.features.payment.comandos.CrearCobroCommand;
import com.gg.turnlook.features.payment.records.CobroCreado;
import com.gg.turnlook.features.payment.records.PagoProveedor;


import java.util.List;
import java.util.Map;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Adaptador de Mercado Pago para el prototipo académico. Usa el token de la
 * aplicación (cobro a nombre de AppointMee), nunca OAuth de vendedor.
 */
@Component
public class MercadoPagoSandboxAdapter implements PaymentGateway {

    private final MercadoPagoApi api;
    private final MercadoPagoProperties properties;
    private final PaymentConfigurationRepository configurationRepository;

    public MercadoPagoSandboxAdapter(MercadoPagoApi api, MercadoPagoProperties properties) {
        this(api, properties, null);
    }

    @Autowired
    public MercadoPagoSandboxAdapter(MercadoPagoApi api, MercadoPagoProperties properties,
                                     PaymentConfigurationRepository configurationRepository) {
        this.api = api;
        this.properties = properties;
        this.configurationRepository = configurationRepository;
    }

    /**
     * Convierte el comando de dominio en una preferencia y devuelve su URL de checkout.
     *
     * <p>El token de aplicación y la clave de idempotencia viajan solo a la capa HTTP;
     * ninguno se incluye en el resultado ni en las respuestas del controlador.</p>
     *
     * @param command importe, descripción, pagador y clave de idempotencia
     * @return referencia de la preferencia, enlace de pago y estado inicial traducido
     * @throws PaymentProviderException si falla la creación en Mercado Pago
     */
    @Override
    public CobroCreado crearCobro(CrearCobroCommand command) {
        String accountReference;
        if (configurationRepository == null || command.sucursalId() == null) {
            accountReference = "sandbox-default";
        } else {
            accountReference = configurationRepository
                    .findBySucursalIdAndProviderCode(command.sucursalId(), "MERCADOPAGO")
                    .filter(PaymentConfiguration::isActive)
                    .filter(config -> config.getEnvironment() == PaymentEnvironment.TEST)
                    .filter(PaymentConfiguration::isOauthConnected)
                    .map(PaymentConfiguration::getAccountReference)
                    .filter(value -> value != null && !value.isBlank())
                    .orElseThrow(() -> new PaymentProviderException(
                            "La sucursal no tiene una cuenta Mercado Pago activa", null));
        }
        PreferenciaRequest request = new PreferenciaRequest(
                List.of(new PreferenciaRequest.Item(
                        "Cobro turno " + command.pagoId(),
                        command.descripcion(),
                        1,
                        command.moneda(),
                        command.monto())),
                String.valueOf(command.pagoId()),
                properties.getNotificationUrl(),
                new PreferenciaRequest.Payer(command.emailPagador()),
                Map.of("appointmee_sucursal_id", String.valueOf(command.sucursalId()),
                        "appointmee_provider_account", accountReference),
                command.monto()
                        .multiply(properties.getMarketplaceFeePercent())
                        .divide(new java.math.BigDecimal("100"), 2, RoundingMode.HALF_UP));

        try {
            PreferenciaResponse response = api.crearPreferencia(
                    request, properties.getAccessToken(), command.idempotencyKey());
            return new CobroCreado(
                    response.id(),
                    response.initPoint(),
                    request.externalReference(),
                    EstadoPagoProveedor.desdeProveedor(response.status(), null).aPaymentState());
        } catch (RuntimeException e) {
            throw new PaymentProviderException("No se pudo crear el cobro en Mercado Pago", e);
        }
    }

    /**
     * Consulta un pago al proveedor y traduce su estado al lenguaje del dominio.
     *
     * @param proveedorReferencia identificador del pago en Mercado Pago
     * @return estado del pago y referencia externa recuperada
     * @throws PaymentProviderException si falla la consulta al proveedor
     */
    @Override
    public PagoProveedor consultarPago(String proveedorReferencia) {
        try {
            PagoApiResponse response = api.obtenerPago(
                    proveedorReferencia, properties.getAccessToken());
            return new PagoProveedor(
                    response.id(),
                    response.externalReference(),
                    EstadoPagoProveedor
                            .desdeProveedor(response.status(), response.statusDetail())
                            .aPaymentState());
        } catch (RuntimeException e) {
            throw new PaymentProviderException("No se pudo consultar el cobro en Mercado Pago", e);
        }
    }
}
