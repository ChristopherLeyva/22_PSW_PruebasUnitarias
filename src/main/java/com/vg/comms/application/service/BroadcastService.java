package com.vg.comms.application.service;

import com.vg.comms.application.port.in.BroadcastUseCase;
import com.vg.comms.application.port.out.EnrollmentClient;
import com.vg.comms.application.port.out.NotificationBroadcastMessageRepository;
import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.application.port.out.UserServiceClient;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.vg.comms.domain.model.BroadcastMessage;
import com.vg.comms.domain.model.NotificationHistory;
import com.vg.comms.domain.model.NotificationInbox;
import com.vg.comms.application.port.out.NotificationHistoryRepository;
import com.vg.comms.domain.service.TemplateRenderer;
import com.vg.comms.domain.service.TemplateVariableResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BroadcastService implements BroadcastUseCase {

    private static final Logger log = LoggerFactory.getLogger(BroadcastService.class);

    private final NotificationTemplateRepository templateRepo;
    private final NotificationInboxRepository inboxRepo;
    private final NotificationHistoryRepository historyRepo;
    private final NotificationBroadcastMessageRepository broadcastMsgRepo;
    private final TemplateRenderer renderer;
    private final TemplateVariableResolver variableResolver;
    private final UserServiceClient userClient;
    private final EnrollmentClient enrollmentClient;

    public BroadcastService(NotificationTemplateRepository templateRepo,
                             NotificationInboxRepository inboxRepo,
                             NotificationHistoryRepository historyRepo,
                             NotificationBroadcastMessageRepository broadcastMsgRepo,
                             TemplateRenderer renderer,
                             TemplateVariableResolver variableResolver,
                             UserServiceClient userClient,
                             EnrollmentClient enrollmentClient) {
        this.templateRepo = templateRepo;
        this.inboxRepo = inboxRepo;
        this.historyRepo = historyRepo;
        this.broadcastMsgRepo = broadcastMsgRepo;
        this.renderer = renderer;
        this.variableResolver = variableResolver;
        this.userClient = userClient;
        this.enrollmentClient = enrollmentClient;
    }

    @Override
    @Transactional
    public Mono<BroadcastMessage> enviarComunicado(List<UUID> destinatariosIds, String plantillaId,
                                                     String prioridad, UUID senderUserId,
                                                     String segmentType, Map<String, String> variables) {
        String prioridadFinal = prioridad != null ? prioridad : "normal";

        return templateRepo.findByCode(plantillaId)
                .switchIfEmpty(Mono.error(new TemplateNotFoundException(
                        "Plantilla no encontrada: " + plantillaId)))
                .flatMap(template -> {
                    BroadcastMessage audit = new BroadcastMessage();
                    audit.setSenderUserId(senderUserId);
                    audit.setSenderRole("DIRECTOR");
                    audit.setSegmentType(segmentType != null ? segmentType : "CUSTOM");
                    audit.setPlantillaId(plantillaId);
                    audit.setRecipientCount(destinatariosIds.size());
                    audit.setStatus("SENT");
                    audit.setSentAt(LocalDateTime.now());

                    return Flux.fromIterable(destinatariosIds)
                            .flatMap(destId -> enviarIndividual(destId, template.getBodyTemplate(),
                                    template.getSubject(), plantillaId, prioridadFinal,
                                    template.getEventName(), variables, senderUserId), 10)
                            .then(broadcastMsgRepo.save(audit))
                            .doOnSuccess(v -> log.info("Broadcast enviado: {} destinatarios, plantilla={}",
                                    destinatariosIds.size(), plantillaId));
                });
    }

    private Mono<Void> enviarIndividual(UUID destinatarioId, String bodyTemplate, String subjectTemplate,
                                         String plantillaId, String prioridad, String eventName,
                                         Map<String, String> variables, UUID senderUserId) {
        return variableResolver.resolve(destinatarioId, bodyTemplate, variables)
                .flatMap(resolvedVars -> {
                    String body = renderer.render(bodyTemplate, resolvedVars);
                    String subject = renderer.render(subjectTemplate, resolvedVars);

                    NotificationInbox inbox = new NotificationInbox();
                    inbox.setRecipientUserId(destinatarioId);
                    inbox.setSenderUserId(senderUserId);
                    inbox.setPlantillaId(plantillaId);
                    inbox.setTitle(subject);
                    inbox.setBody(body);
                    inbox.setChannel("web");
                    inbox.setCategory(eventName);
                    inbox.setIsRead(false);
                    inbox.setCreatedAt(LocalDateTime.now());

                    NotificationHistory history = new NotificationHistory();
                    history.setDestinatarioId(destinatarioId);
                    history.setSenderUserId(senderUserId);
                    history.setCanal("web");
                    history.setPlantillaId(plantillaId);
                    history.setTitle(subject);
                    history.setBody(body);
                    history.setStatus("SENT");
                    history.setSentAt(LocalDateTime.now());

                    return inboxRepo.save(inbox)
                            .then(historyRepo.save(history))
                            .then();
                });
    }

    @Override
    public Mono<List<UUID>> obtenerDestinatarios(String segmentType, Integer gradeId, Integer sectionId) {
        return switch (segmentType != null ? segmentType.toLowerCase() : "all") {
            case "grade" -> {
                if (gradeId == null) {
                    yield Mono.just(Collections.emptyList());
                }
                int yearId = LocalDateTime.now().getYear();
                yield enrollmentClient.obtenerAlumnosPorGrado(gradeId, yearId)
                        .flatMap(studentIds -> resolverPadres(studentIds));
            }
            case "section" -> {
                if (gradeId == null || sectionId == null) {
                    yield Mono.just(Collections.emptyList());
                }
                int yearId = LocalDateTime.now().getYear();
                yield enrollmentClient.obtenerAlumnosPorSeccion(gradeId, sectionId, yearId)
                        .flatMap(studentIds -> resolverPadres(studentIds));
            }
            default -> userClient.obtenerTodosLosPadres();
        };
    }

    private Mono<List<UUID>> resolverPadres(List<UUID> studentIds) {
        if (studentIds.isEmpty()) {
            return Mono.just(Collections.emptyList());
        }
        return Flux.fromIterable(studentIds)
                .flatMap(userClient::obtenerPadresDeAlumno)
                .flatMap(Flux::fromIterable)
                .distinct()
                .collectList();
    }
}
