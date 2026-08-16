package com.vg.comms.application.service;

import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.application.port.out.UserServiceClient;
import com.vg.comms.domain.model.NotificationHistory;
import com.vg.comms.domain.model.NotificationInbox;
import com.vg.comms.domain.model.NotificationQueue;
import com.vg.comms.application.port.in.SendUseCase;

import com.vg.comms.application.port.out.NotificationHistoryRepository;

import com.vg.comms.application.port.out.NotificationQueueRepository;
import com.vg.comms.domain.service.TemplateRenderer;
import com.vg.comms.domain.service.TemplateVariableResolver;
import com.vg.comms.application.port.in.dto.HistoryResponse;
import com.vg.comms.application.port.in.dto.PagedResponse;
import com.vg.comms.application.port.in.dto.SendGroupedRequest;
import com.vg.comms.application.port.in.dto.SendRequest;
import com.vg.comms.application.port.in.dto.SendResponse;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class SendService implements SendUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendService.class);

    private final NotificationTemplateRepository templateRepo;
    private final NotificationInboxRepository inboxRepo;
    private final NotificationHistoryRepository historyRepo;
    private final NotificationQueueRepository queueRepo;
    private final TemplateRenderer renderer;
    private final TemplateVariableResolver variableResolver;
    private final UserServiceClient userClient;
    private final ObjectMapper objectMapper;
    private final Counter sendCounter;
    private final Counter sendErrorCounter;

    @Autowired
    @Lazy
    private SendService self;

    public SendService(NotificationTemplateRepository templateRepo,
                        NotificationInboxRepository inboxRepo,
                        NotificationHistoryRepository historyRepo,
                        NotificationQueueRepository queueRepo,
                        TemplateRenderer renderer,
                        TemplateVariableResolver variableResolver,
                        UserServiceClient userClient,
                        ObjectMapper objectMapper,
                        MeterRegistry meterRegistry) {
        this.templateRepo = templateRepo;
        this.inboxRepo = inboxRepo;
        this.historyRepo = historyRepo;
        this.queueRepo = queueRepo;
        this.renderer = renderer;
        this.variableResolver = variableResolver;
        this.userClient = userClient;
        this.objectMapper = objectMapper;
        this.sendCounter = Counter.builder("notification.send.total")
                .description("Total de notificaciones enviadas")
                .register(meterRegistry);
        this.sendErrorCounter = Counter.builder("notification.send.errors")
                .description("Total de errores al enviar")
                .register(meterRegistry);
    }

    @Override
    @Transactional
    public Mono<SendResponse> send(SendRequest request) {
        String canal = request.getCanal() != null ? request.getCanal() : "web";
        String prioridad = request.getPrioridad() != null ? request.getPrioridad() : "normal";

        Mono<SendResponse> idempotencyCheck = request.getIdempotencyKey() != null
                ? inboxRepo.findByIdempotencyKey(request.getIdempotencyKey())
                        .flatMap(existing -> Mono.just(new SendResponse(existing.getId(), "SENT",
                                "Notificación ya procesada (duplicado)")))
                : Mono.empty();

        return idempotencyCheck
                .switchIfEmpty(Mono.defer(() -> userClient.validarUsuario(request.getDestinatarioId())
                .flatMap(usuarioValido -> {
                    if (!usuarioValido) {
                        log.warn("destinatario_id {} no encontrado en User service, se procede igual", request.getDestinatarioId());
                    }
                    return templateRepo.findByCode(request.getPlantillaId());
                })
                .switchIfEmpty(Mono.error(new TemplateNotFoundException(
                        "Plantilla no encontrada: " + request.getPlantillaId())))
                .flatMap(template -> variableResolver.resolve(
                        request.getDestinatarioId(),
                        template.getBodyTemplate(),
                        request.getVariables())
                .flatMap(resolvedVars -> {
                    String body = renderer.render(template.getBodyTemplate(), resolvedVars);
                    String subject = renderer.render(template.getSubject(), resolvedVars);

                    UUID senderId = request.getSenderUserId() != null
                            ? request.getSenderUserId()
                            : request.getDestinatarioId();

                    NotificationInbox inbox = new NotificationInbox();
                    inbox.setRecipientUserId(request.getDestinatarioId());
                    inbox.setSenderUserId(senderId);
                    inbox.setStudentId(null);
                    inbox.setPlantillaId(request.getPlantillaId());
                    inbox.setIdempotencyKey(request.getIdempotencyKey());
                    inbox.setTitle(subject);
                    inbox.setBody(body);
                    inbox.setChannel(canal);
                    inbox.setCategory(template.getEventName());
                    inbox.setIsRead(false);
                    inbox.setCreatedAt(LocalDateTime.now());

                    NotificationHistory history = new NotificationHistory();
                    history.setDestinatarioId(request.getDestinatarioId());
                    history.setSenderUserId(senderId);
                    history.setCanal(canal);
                    history.setPlantillaId(request.getPlantillaId());
                    history.setVariables(toJson(request.getVariables()));
                    history.setTitle(subject);
                    history.setBody(body);
                    history.setStatus("SENT");
                    history.setSentAt(LocalDateTime.now());

                    return inboxRepo.save(inbox)
                            .flatMap(savedInbox -> historyRepo.save(history)
                            .then(queueIfExterno(canal, request, body, prioridad))
                            .doOnSuccess(v -> {
                                sendCounter.increment();
                                log.info("Notificación enviada: {} canal={} plantilla={}",
                                        savedInbox.getId(), canal, request.getPlantillaId());
                            })
                            .doOnError(e -> {
                                sendErrorCounter.increment();
                                log.error("Error enviando notificación: {}", e.getMessage());
                            })
                            .thenReturn(new SendResponse(savedInbox.getId(), "SENT",
                                    "Notificación enviada correctamente")));
                }))));
    }

    @Override
    public Mono<SendResponse> sendGrouped(SendGroupedRequest request) {
        return Flux.fromIterable(request.getNotifications())
                .flatMap(req -> self.send(req)
                        .onErrorResume(e -> {
                            log.error("Error en notificación grouped: {}", e.getMessage());
                            return Mono.just(new SendResponse(null, "FAILED", e.getMessage()));
                        }), 10)
                .collectList()
                .map(results -> {
                    long sent = results.stream().filter(r -> "SENT".equals(r.getStatus())).count();
                    long total = results.size();
                    String status;
                    if (sent == total) {
                        status = "SENT";
                    } else if (sent > 0) {
                        status = "PARTIAL";
                    } else {
                        status = "FAILED";
                    }
                    return new SendResponse(
                            UUID.randomUUID(),
                            status,
                            sent + " de " + total + " notificaciones enviadas");
                });
    }

    @Override
    public Mono<PagedResponse<HistoryResponse>> getHistory(UUID destinatarioId, int page, int size) {
        int offset = page * size;
        return historyRepo.findByDestinatarioIdPaginated(destinatarioId, offset, size)
                .collectList()
                .zipWith(historyRepo.countByDestinatarioId(destinatarioId))
                .map(tuple -> {
                    var list = tuple.getT1().stream().map(h -> {
                        HistoryResponse hr = new HistoryResponse();
                        hr.setId(h.getId());
                        hr.setDestinatarioId(h.getDestinatarioId());
                        hr.setSenderUserId(h.getSenderUserId());
                        hr.setCanal(h.getCanal());
                        hr.setPlantillaId(h.getPlantillaId());
                        hr.setTitulo(h.getTitle());
                        hr.setCuerpo(h.getBody());
                        hr.setEstado(h.getStatus());
                        hr.setChannelStatus(h.getChannelStatus());
                        hr.setErrorMessage(h.getErrorMessage());
                        hr.setSentAt(h.getSentAt());
                        return hr;
                    }).toList();
                    return new PagedResponse<>(list, page, size, tuple.getT2());
                });
    }

    private Mono<Void> queueIfExterno(String canal, SendRequest request, String body, String prioridad) {
        if (!"externo".equalsIgnoreCase(canal) && !"ambos".equalsIgnoreCase(canal)) {
            return Mono.empty();
        }
        NotificationQueue queue = new NotificationQueue(
                request.getDestinatarioId(), canal, request.getPlantillaId(),
                toJson(request.getVariables()),
                prioridad);
        return queueRepo.save(queue).then();
    }

    private String toJson(Map<String, String> variables) {
        if (variables == null || variables.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(variables);
        } catch (JsonProcessingException e) {
            log.error("Error al serializar variables a JSON: {}", e.getMessage());
            return "{}";
        }
    }
}
