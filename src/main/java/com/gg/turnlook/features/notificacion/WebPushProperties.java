package com.gg.turnlook.features.notificacion;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.webpush")
public class WebPushProperties {
    private boolean enabled;
    private String subject;
    private String publicKey;
    private String privateKey;
}
