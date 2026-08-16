package com.vg.comms.application.port.out;

import com.vg.comms.domain.model.NotificationTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationTemplateRepository {
    Mono<NotificationTemplate> save(NotificationTemplate template);
    Mono<NotificationTemplate> findById(UUID id);
    Mono<NotificationTemplate> findByCode(String code);
    Flux<NotificationTemplate> findAll();
    Flux<NotificationTemplate> findAllActive();
    Mono<Void> deleteById(UUID id);
    Flux<NotificationTemplate> findByEventName(String eventName);
}
