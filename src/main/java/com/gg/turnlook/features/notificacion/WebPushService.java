package com.gg.turnlook.features.notificacion;

import java.util.List;
import lombok.RequiredArgsConstructor;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.springframework.stereotype.Service;

/** Registra suscripciones y envía Web Push cuando VAPID está configurado. */
@Service
@RequiredArgsConstructor
public class WebPushService {
    private final PushSubscriptionRepository repository;
    private final WebPushProperties properties;

    public void registrar(String email, PushSubscriptionRequest request,
                          com.gg.turnlook.features.usuario.Usuario usuario) {
        if (request == null || request.endpoint() == null || !request.endpoint().startsWith("https://")
                || request.keys() == null || request.keys().p256dh() == null
                || request.keys().auth() == null) {
            throw new IllegalArgumentException("La suscripción push no es válida");
        }
        PushSubscription subscription = repository.findByEndpoint(request.endpoint())
                .orElseGet(PushSubscription::new);
        subscription.setUsuario(usuario);
        subscription.setEndpoint(request.endpoint());
        subscription.setP256dh(request.keys().p256dh());
        subscription.setAuth(request.keys().auth());
        repository.save(subscription);
    }

    public void eliminar(String email, String endpoint) {
        if (endpoint != null) repository.deleteByEndpointAndUsuarioEmail(endpoint, email);
    }

    public void enviar(String email, String payload) {
        if (!properties.isEnabled() || properties.getPublicKey().isBlank()
                || properties.getPrivateKey().isBlank()) return;
        try {
            PushService push = new PushService(
                    properties.getPublicKey(), properties.getPrivateKey(), properties.getSubject());
            List<PushSubscription> subscriptions = repository.findByUsuarioEmail(email);
            for (PushSubscription saved : subscriptions) {
                Subscription subscription = new Subscription(saved.getEndpoint(),
                        new Subscription.Keys(saved.getP256dh(), saved.getAuth()));
                var response = push.send(new Notification(subscription, payload));
                int status = response.getStatusLine().getStatusCode();
                if (status == 404 || status == 410) repository.delete(saved);
            }
        } catch (Exception error) {
            // El push es secundario; el outbox WebSocket sigue siendo la fuente de verdad.
        }
    }
}
