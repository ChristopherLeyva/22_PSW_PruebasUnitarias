package com.vg.comms.application.port.in;

import com.vg.comms.domain.model.NotificationTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface TemplateUseCase {
    Flux<NotificationTemplate> listarTodas();
    Flux<NotificationTemplate> listarActivas();
    Mono<NotificationTemplate> obtenerPorId(UUID id);
    Mono<NotificationTemplate> crear(String code, String eventName, String description,
                                      String channel, String subject, String bodyTemplate,
                                      Boolean isActive);
    Mono<NotificationTemplate> actualizar(UUID id, String code, String eventName, String description,
                                           String channel, String subject, String bodyTemplate,
                                           Boolean isActive);
    Mono<Void> eliminar(UUID id);
    Flux<NotificationTemplate> buscarPorCategoria(String code, String eventName);
    Mono<NotificationTemplate> buscarPorCodigo(String code);
}
