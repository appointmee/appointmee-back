package com.gg.turnlook.features.chat.ws;

import lombok.AllArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configuración STOMP sobre WebSocket nativa (sin SockJS).
 * El canal de entrada registra el interceptor JWT, que autentica el CONNECT y comprueba
 * la participación antes de aceptar SUBSCRIBE o SEND en canales de conversación.
 */
@Configuration
@EnableWebSocketMessageBroker
@AllArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtChannelInterceptor jwtChannelInterceptor;

    /**
     * Habilita el broker simple para difundir por tema y el prefijo de entrada de la aplicación.
     *
     * @param registry configuración del broker STOMP
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    /**
     * Registra el endpoint de handshake, sin fallback SockJS.
     *
     * @param registry registro de endpoints STOMP
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Misma lista que SecurityConfig.corsConfigurationSource(): hay que mantener
        // ambos orígenes sincronizados o el handshake se rechazará según la puerta elegida.
        registry.addEndpoint("/ws").setAllowedOrigins(
                "http://127.0.0.1:3000",
                "http://localhost:3000",
                "http://127.0.0.1:4200",
                "http://localhost:4200",
                "http://127.0.0.1:8080",
                "http://localhost:8080",
                "https://appointmee-front.vercel.app",
                "https://appointmee-front-production.up.railway.app",
                "https://appointmee-vcs2.onrender.com",
                "https://appointmee.duckdns.org");
    }

    /**
     * Inserta el interceptor JWT antes de que los frames lleguen al broker o al controller.
     *
     * @param registration registro del canal de entrada del cliente
     */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(jwtChannelInterceptor);
    }
}
