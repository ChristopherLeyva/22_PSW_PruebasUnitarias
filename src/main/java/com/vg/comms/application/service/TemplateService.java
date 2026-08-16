package com.vg.comms.application.service;

import com.vg.comms.application.port.in.TemplateUseCase;
import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.vg.comms.domain.model.NotificationTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class TemplateService implements TemplateUseCase {

    private final NotificationTemplateRepository templateRepository;

    public TemplateService(NotificationTemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
    }

    @Override
    public Flux<NotificationTemplate> listarTodas() {
        return templateRepository.findAll();
    }

    @Override
    public Flux<NotificationTemplate> listarActivas() {
        return templateRepository.findAllActive();
    }

    @Override
    public Mono<NotificationTemplate> obtenerPorId(UUID id) {
        return templateRepository.findById(id)
                .switchIfEmpty(Mono.error(new TemplateNotFoundException(id.toString())));
    }

    @Override
    @Transactional
    public Mono<NotificationTemplate> crear(String code, String eventName, String description,
                                             String channel, String subject, String bodyTemplate,
                                             Boolean isActive) {
        NotificationTemplate template = new NotificationTemplate();
        template.setCode(code);
        template.setEventName(eventName);
        template.setDescription(description);
        template.setChannel(channel);
        template.setSubject(subject);
        template.setBodyTemplate(bodyTemplate);
        template.setIsActive(isActive != null ? isActive : true);
        template.setVersion(1);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        return templateRepository.save(template);
    }

    @Override
    @Transactional
    public Mono<NotificationTemplate> actualizar(UUID id, String code, String eventName, String description,
                                                  String channel, String subject, String bodyTemplate,
                                                  Boolean isActive) {
        return templateRepository.findById(id)
                .switchIfEmpty(Mono.error(new TemplateNotFoundException(id.toString())))
                .flatMap(template -> {
                    if (code != null) template.setCode(code);
                    if (eventName != null) template.setEventName(eventName);
                    if (description != null) template.setDescription(description);
                    if (channel != null) template.setChannel(channel);
                    if (subject != null) template.setSubject(subject);
                    if (bodyTemplate != null) template.setBodyTemplate(bodyTemplate);
                    if (isActive != null) template.setIsActive(isActive);
                    template.setUpdatedAt(LocalDateTime.now());
                    return templateRepository.save(template).thenReturn(template);
                });
    }

    @Override
    @Transactional
    public Mono<Void> eliminar(UUID id) {
        return templateRepository.findById(id)
                .switchIfEmpty(Mono.error(new TemplateNotFoundException(id.toString())))
                .flatMap(template -> templateRepository.deleteById(template.getId()));
    }

    @Override
    public Mono<NotificationTemplate> buscarPorCodigo(String code) {
        return templateRepository.findByCode(code)
                .switchIfEmpty(Mono.error(new TemplateNotFoundException("code: " + code)));
    }

    @Override
    public Flux<NotificationTemplate> buscarPorCategoria(String code, String eventName) {
        if (code != null) {
            return templateRepository.findByCode(code).flux();
        }
        if (eventName != null) {
            return templateRepository.findByEventName(eventName);
        }
        return templateRepository.findAll();
    }
}
