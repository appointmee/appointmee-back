package com.gg.turnlook.features.mercadopago;

import com.gg.turnlook.common.exception.BadRequestException;
import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.pago.PaymentConfiguration;
import com.gg.turnlook.features.pago.PaymentConfigurationService;
import com.gg.turnlook.features.pago.PaymentEnvironment;
import com.gg.turnlook.features.pago.PaymentConfigurationRepository;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.sucursal.SucursalRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

/** Vinculación OAuth por sucursal, sin guardar secretos en el dominio. */
@Service
public class MercadoPagoOAuthService {

    private static final Duration STATE_TTL = Duration.ofMinutes(10);

    private final SucursalRepository sucursalRepository;
    private final PaymentConfigurationRepository configurationRepository;
    private final PaymentConfigurationService configurationService;
    private final MercadoPagoOAuthProperties properties;

    public MercadoPagoOAuthService(SucursalRepository sucursalRepository,
                                   PaymentConfigurationRepository configurationRepository,
                                   PaymentConfigurationService configurationService,
                                   MercadoPagoOAuthProperties properties) {
        this.sucursalRepository = sucursalRepository;
        this.configurationRepository = configurationRepository;
        this.configurationService = configurationService;
        this.properties = properties;
    }

    @Transactional
    public String iniciar(Integer sucursalId) {
        Sucursal sucursal = sucursalRepository.findById(sucursalId)
                .orElseThrow(() -> new NotFoundException("Sucursal no encontrada"));
        PaymentConfiguration configuration = configurationService.obtenerSandbox(sucursal);
        String state = UUID.randomUUID().toString();
        configuration.setOauthState(state);
        configuration.setOauthStateExpiresAt(LocalDateTime.now().plus(STATE_TTL));
        configurationRepository.save(configuration);

        if (properties.isMock()) {
            return UriComponentsBuilder.fromUriString(properties.getRedirectUrl())
                    .queryParam("sucursal_id", sucursalId)
                    .queryParam("state", state)
                    .queryParam("code", "sandbox-code-" + sucursalId)
                    .toUriString();
        }
        if (properties.getClientId() == null || properties.getClientId().isBlank()) {
            throw new BadRequestException("Falta configurar el client_id de Mercado Pago");
        }
        return UriComponentsBuilder.fromUriString(properties.getAuthorizationUrl())
                .queryParam("client_id", properties.getClientId())
                .queryParam("response_type", "code")
                .queryParam("platform_id", "mp")
                .queryParam("redirect_uri", properties.getRedirectUrl())
                .queryParam("state", state)
                .toUriString();
    }

    @Transactional
    public PaymentConfiguration completar(Integer sucursalId, String state, String code) {
        PaymentConfiguration configuration = configurationRepository
                .findBySucursalIdAndProviderCode(sucursalId, PaymentConfigurationService.MERCADOPAGO)
                .orElseThrow(() -> new NotFoundException("Configuración de pagos no encontrada"));
        if (state == null || !state.equals(configuration.getOauthState())
                || configuration.getOauthStateExpiresAt() == null
                || configuration.getOauthStateExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("El estado OAuth es inválido o expiró");
        }
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Mercado Pago no devolvió un código OAuth");
        }
        if (!properties.isMock()) {
            throw new BadRequestException(
                    "El intercambio OAuth productivo requiere configurar el cliente seguro");
        }
        configuration.setOauthConnected(true);
        configuration.setOauthAccountId("sandbox-account-" + sucursalId);
        configuration.setOauthState(null);
        configuration.setOauthStateExpiresAt(null);
        configuration.setEnvironment(PaymentEnvironment.TEST);
        return configurationRepository.save(configuration);
    }
}
