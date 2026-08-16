package com.vg.comms.application.port.out;

import com.vg.comms.domain.model.NotificationQueue;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface NotificationQueueRepository {

    Mono<NotificationQueue> save(NotificationQueue queue);
    Flux<NotificationQueue> findPendingForRetry(String status, int limit);
}
