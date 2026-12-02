package com.gg.turnlook.features.notificacion;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/** Suscripción de cada instancia a los eventos publicados por las demás. */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.realtime.redis.enabled", havingValue = "true")
public class RealtimeRedisConfiguration {

    private final RealtimeRedisRelay relay;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    @Bean
    MessageListenerAdapter realtimeRedisListener() {
        return new MessageListenerAdapter((MessageListener) (message, pattern) -> {
            try {
                RealtimeRedisRelay.RedisEvent event = objectMapper.readValue(
                        message.getBody(), RealtimeRedisRelay.RedisEvent.class);
                if (!relay.nodeId().equals(event.origin())) {
                    if (event.recipient() == null) {
                        messagingTemplate.convertAndSend(event.destination(), event.payload());
                        return;
                    }
                    messagingTemplate.convertAndSendToUser(
                            event.recipient(), event.destination(), event.payload());
                }
            } catch (Exception ignored) {
                // El outbox mantiene la entrega local; un frame Redis inválido no
                // debe detener el contenedor de suscripción.
            }
        });
    }

    @Bean
    RedisMessageListenerContainer realtimeRedisContainer(
            RedisConnectionFactory connectionFactory,
            MessageListenerAdapter listener,
            @Value("${app.realtime.redis.channel:appointmee:realtime}") String channel) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(listener, new ChannelTopic(channel));
        return container;
    }

    private interface MessageListener extends org.springframework.data.redis.connection.MessageListener {
    }
}
