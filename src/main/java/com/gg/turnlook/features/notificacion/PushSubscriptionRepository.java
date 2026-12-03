package com.gg.turnlook.features.notificacion;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    List<PushSubscription> findByUsuarioEmail(String email);
    Optional<PushSubscription> findByEndpoint(String endpoint);
    void deleteByEndpointAndUsuarioEmail(String endpoint, String email);
}
