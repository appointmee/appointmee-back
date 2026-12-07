package com.gg.turnlook.config;

import com.gg.turnlook.features.notificacion.WebPushProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Impide iniciar una instancia productiva incompleta. En desarrollo y tests se
 * conserva el sandbox, pero producción no puede arrancar con integraciones mock.
 */
@Component
@ConditionalOnProperty(name = "app.integrations.required", havingValue = "true")
public class RequiredIntegrationsGuard {

    private final WebPushProperties webPush;
    private final boolean redisEnabled;

    public RequiredIntegrationsGuard(
            WebPushProperties webPush,
            @Value("${app.realtime.redis.enabled:false}") boolean redisEnabled) {
        this.webPush = webPush;
        this.redisEnabled = redisEnabled;
        validar();
    }

    private void validar() {
        List<String> faltantes = new ArrayList<>();
        if (!redisEnabled) faltantes.add("REALTIME_REDIS_ENABLED=true");
        if (!webPush.isEnabled() || blank(webPush.getPublicKey())
                || blank(webPush.getPrivateKey())) {
            faltantes.add("WEBPUSH_ENABLED=true y claves VAPID");
        }
        if (!faltantes.isEmpty()) {
            throw new IllegalStateException(
                    "INTEGRATIONS_REQUIRED=true pero faltan integraciones productivas: "
                            + String.join(", ", faltantes));
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
