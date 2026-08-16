package com.vg.comms.application.port.out;

import com.vg.comms.domain.model.NotificationHistory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationHistoryRepository {

    Mono<NotificationHistory> save(NotificationHistory history);
    Flux<NotificationHistory> findByDestinatarioId(UUID destinatarioId);
    Flux<NotificationHistory> findByDestinatarioIdPaginated(UUID destinatarioId, int offset, int limit);
    Mono<Long> countByDestinatarioId(UUID destinatarioId);
}
