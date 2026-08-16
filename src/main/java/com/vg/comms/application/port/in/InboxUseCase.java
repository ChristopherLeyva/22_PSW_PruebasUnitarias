package com.vg.comms.application.port.in;

import com.vg.comms.domain.model.NotificationInbox;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface InboxUseCase {
    Flux<NotificationInbox> obtenerBandeja(UUID recipientUserId, Integer limit, Integer offset);
    Mono<NotificationInbox> marcarLeida(UUID id, UUID recipientUserId);
    Mono<Integer> marcarTodasLeidas(UUID userId);
}
