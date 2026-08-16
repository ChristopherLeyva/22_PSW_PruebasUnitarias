package com.vg.comms.application.port.out;

import com.vg.comms.domain.model.BroadcastMessage;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationBroadcastMessageRepository {
    Mono<BroadcastMessage> save(BroadcastMessage message);
    Mono<BroadcastMessage> findById(UUID id);
}
