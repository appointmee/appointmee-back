package com.gg.turnlook.features.notificacion;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.ObjectProvider;

/** Publica eventos persistidos y reintenta fallos sin perder avisos. */
@Component
@RequiredArgsConstructor
public class RealtimeOutboxPublisher {

    private final RealtimeOutboxRepository repository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectProvider<RealtimeRedisRelay> redisRelay;
    private final WebPushService webPushService;

    @Scheduled(fixedDelayString = "${app.realtime.outbox.poll-ms:1000}")
    @Transactional
    public void publishPending() {
        List<RealtimeOutboxEvent> events =
                repository.findPending(LocalDateTime.now(), PageRequest.of(0, 100));
        for (RealtimeOutboxEvent event : events) {
            try {
                RealtimeRedisRelay relay = redisRelay.getIfAvailable();
                if (relay != null) {
                    relay.publish(event.getRecipient(), event.getDestination(), event.getPayload());
                }
                messagingTemplate.convertAndSendToUser(
                        event.getRecipient(), event.getDestination(), event.getPayload());
                webPushService.enviar(event.getRecipient(), event.getPayload());
                event.setPublishedAt(LocalDateTime.now());
                event.setLastError(null);
            } catch (RuntimeException error) {
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError(error.getClass().getSimpleName());
                long delay = Math.min(300, 1L << Math.min(event.getAttempts(), 8));
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delay));
            }
            repository.save(event);
        }
    }
}
