package com.gg.turnlook.features.notificacion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Difusión entre nodos mediante Redis Pub/Sub. */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.realtime.redis.enabled", havingValue = "true")
public class RealtimeRedisRelay {

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    @Value("${app.realtime.redis.channel:appointmee:realtime}")
    private String channel;

    private final String nodeId = UUID.randomUUID().toString();

    public String nodeId() {
        return nodeId;
    }

    public void publish(String recipient, String destination, String payload) {
        try {
            redis.convertAndSend(channel, objectMapper.writeValueAsString(
                    new RedisEvent(nodeId, recipient, destination, payload)));
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("No se pudo publicar el evento en Redis", error);
        }
    }

    public void publishPublic(String destination, String payload) {
        publish(null, destination, payload);
    }

    public record RedisEvent(String origin, String recipient, String destination, String payload) {
    }
}
