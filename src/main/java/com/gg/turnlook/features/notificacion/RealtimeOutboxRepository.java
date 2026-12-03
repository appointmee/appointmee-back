package com.gg.turnlook.features.notificacion;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RealtimeOutboxRepository extends JpaRepository<RealtimeOutboxEvent, Long> {

    @Query("""
            select e from RealtimeOutboxEvent e
            where e.publishedAt is null and e.nextAttemptAt <= :now
            order by e.id asc
            """)
    List<RealtimeOutboxEvent> findPending(@Param("now") LocalDateTime now, Pageable pageable);
}
