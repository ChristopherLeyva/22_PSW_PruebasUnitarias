package com.vg.comms.application.service;

import com.vg.comms.application.port.in.InboxUseCase;
import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.domain.exception.NotificationNotFoundException;
import com.vg.comms.domain.model.NotificationInbox;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
public class InboxService implements InboxUseCase {

    private final NotificationInboxRepository inboxRepo;

    public InboxService(NotificationInboxRepository inboxRepo) {
        this.inboxRepo = inboxRepo;
    }

    @Override
    public Flux<NotificationInbox> obtenerBandeja(UUID recipientUserId, Integer limit, Integer offset) {
        int pageSize = limit != null ? limit : 20;
        int pageOffset = offset != null ? offset : 0;
        return inboxRepo.findByRecipientUserIdPaginated(recipientUserId, pageSize, pageOffset);
    }

    @Override
    @Transactional
    public Mono<Integer> marcarTodasLeidas(UUID userId) {
        return inboxRepo.markAllAsReadByUserId(userId);
    }

    @Override
    @Transactional
    public Mono<NotificationInbox> marcarLeida(UUID id, UUID recipientUserId) {
        return inboxRepo.findById(id)
                .filter(n -> n.getRecipientUserId().equals(recipientUserId))
                .switchIfEmpty(Mono.error(new NotificationNotFoundException("Notificación no encontrada: " + id)))
                .flatMap(n -> {
                    n.marcarLeida();
                    return inboxRepo.save(n);
                });
    }
}
