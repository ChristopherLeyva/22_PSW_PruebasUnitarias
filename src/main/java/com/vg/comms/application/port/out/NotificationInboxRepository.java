package com.vg.comms.application.port.out;

import com.vg.comms.domain.model.NotificationInbox;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationInboxRepository {
    Mono<NotificationInbox> save(NotificationInbox inbox);
    Mono<NotificationInbox> findById(UUID id);
    Flux<NotificationInbox> findByRecipientUserIdPaginated(UUID recipientUserId, int limit, long offset);
    Mono<NotificationInbox> findByIdempotencyKey(String idempotencyKey);
    Mono<Integer> markAllAsReadByUserId(UUID userId);
}
