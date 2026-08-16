package com.vg.comms.application.service;

import com.vg.comms.application.port.out.EnrollmentClient;
import com.vg.comms.application.port.out.NotificationBroadcastMessageRepository;
import com.vg.comms.application.port.out.NotificationHistoryRepository;
import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.application.port.out.UserServiceClient;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.vg.comms.domain.model.BroadcastMessage;
import com.vg.comms.domain.model.NotificationInbox;
import com.vg.comms.domain.model.NotificationTemplate;
import com.vg.comms.domain.service.TemplateRenderer;
import com.vg.comms.domain.service.TemplateVariableResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("BroadcastService (comunicados masivos)")
class BroadcastServiceTest {

    @Mock
    private NotificationTemplateRepository templateRepo;
    @Mock
    private NotificationInboxRepository inboxRepo;
    @Mock
    private NotificationHistoryRepository historyRepo;
    @Mock
    private NotificationBroadcastMessageRepository broadcastMsgRepo;
    @Mock
    private UserServiceClient userClient;
    @Mock
    private EnrollmentClient enrollmentClient;
    @Mock
    private TemplateVariableResolver variableResolver;

    @Captor
    private ArgumentCaptor<NotificationInbox> inboxCaptor;
    @Captor
    private ArgumentCaptor<BroadcastMessage> broadcastCaptor;

    private final TemplateRenderer renderer = new TemplateRenderer();
    private BroadcastService broadcastService;

    private final UUID senderId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        broadcastService = new BroadcastService(templateRepo, inboxRepo, historyRepo,
                broadcastMsgRepo, renderer, variableResolver, userClient, enrollmentClient);
        when(variableResolver.resolve(any(), any(), any())).thenAnswer(inv -> {
            Map<String, String> vars = inv.getArgument(2);
            return Mono.just(vars != null ? new HashMap<>(vars) : new HashMap<>());
        });
    }

    @Test
    @DisplayName("Caso positivo: envía comunicado a varios destinatarios y registra auditoría")
    void enviarComunicado_shouldSendToAllRecipientsAndAudit() {
        NotificationTemplate template = new NotificationTemplate();
        template.setCode("TPL_009");
        template.setSubject("Comunicado");
        template.setBodyTemplate("Comunicado importante.");
        template.setEventName("COMUNICADO");

        when(templateRepo.findByCode("TPL_009")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(broadcastMsgRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        List<UUID> recipients = List.of(parentId, UUID.randomUUID());

        StepVerifier.create(broadcastService.enviarComunicado(
                        recipients, "TPL_009", "urgente", senderId, "CUSTOM", null))
                .assertNext(audit -> {
                    assertEquals("SENT", audit.getStatus());
                    assertEquals(2, audit.getRecipientCount());
                    assertEquals(senderId, audit.getSenderUserId());
                    assertEquals("DIRECTOR", audit.getSenderRole());
                })
                .verifyComplete();

        verify(broadcastMsgRepo).save(broadcastCaptor.capture());
        assertEquals(2, broadcastCaptor.getValue().getRecipientCount());

        verify(inboxRepo, org.mockito.Mockito.times(2)).save(inboxCaptor.capture());
        assertEquals("web", inboxCaptor.getValue().getChannel());
    }

    @Test
    @DisplayName("Caso excepción: plantilla inexistente aborta el comunicado")
    void enviarComunicado_shouldFailWhenTemplateDoesNotExist() {
        when(templateRepo.findByCode("TPL_999")).thenReturn(Mono.empty());

        StepVerifier.create(broadcastService.enviarComunicado(
                        List.of(parentId), "TPL_999", "normal", senderId, "CUSTOM", null))
                .expectError(TemplateNotFoundException.class)
                .verify();

        verify(broadcastMsgRepo, org.mockito.Mockito.never()).save(any());
    }

    @Test
    @DisplayName("Caso positivo: prioridad nula se resuelve como normal")
    void enviarComunicado_shouldUseDefaultPriorityWhenNull() {
        NotificationTemplate template = new NotificationTemplate();
        template.setCode("TPL_009");
        template.setSubject("Test");
        template.setBodyTemplate("Test body");
        template.setEventName("TEST");

        when(templateRepo.findByCode("TPL_009")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(broadcastMsgRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(broadcastService.enviarComunicado(
                        List.of(parentId), "TPL_009", null, senderId, null, null))
                .assertNext(audit -> {
                    assertEquals("SENT", audit.getStatus());
                    assertEquals("CUSTOM", audit.getSegmentType());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: resuelve variables en el cuerpo del comunicado")
    void enviarComunicado_shouldRenderVariables() {
        NotificationTemplate template = new NotificationTemplate();
        template.setCode("TPL_010");
        template.setSubject("Aviso: {titulo}");
        template.setBodyTemplate("{mensaje}");
        template.setEventName("TUTOR");

        when(templateRepo.findByCode("TPL_010")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(broadcastMsgRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        Map<String, String> variables = Map.of("titulo", "Reunión urgente", "mensaje", "Asistencia mañana");

        StepVerifier.create(broadcastService.enviarComunicado(
                        List.of(parentId), "TPL_010", "urgente", senderId, "CUSTOM", variables))
                .assertNext(audit -> assertEquals("SENT", audit.getStatus()))
                .verifyComplete();

        verify(inboxRepo).save(inboxCaptor.capture());
        assertEquals("Aviso: Reunión urgente", inboxCaptor.getValue().getTitle());
        assertEquals("Asistencia mañana", inboxCaptor.getValue().getBody());
    }

    @Test
    @DisplayName("Caso positivo: segmento por defecto obtiene todos los padres")
    void obtenerDestinatarios_defaultSegment_shouldReturnAllParents() {
        when(userClient.obtenerTodosLosPadres()).thenReturn(Mono.just(List.of(parentId, UUID.randomUUID())));

        StepVerifier.create(broadcastService.obtenerDestinatarios(null, null, null))
                .assertNext(ids -> assertEquals(2, ids.size()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: segmento por grado resuelve los padres de los alumnos")
    void obtenerDestinatarios_segmentGrade_shouldResolveParentsOfStudents() {
        when(enrollmentClient.obtenerAlumnosPorGrado(1, 2026)).thenReturn(Mono.just(List.of(studentId)));
        when(userClient.obtenerPadresDeAlumno(studentId)).thenReturn(Mono.just(List.of(parentId)));

        StepVerifier.create(broadcastService.obtenerDestinatarios("grade", 1, null))
                .assertNext(ids -> {
                    assertEquals(1, ids.size());
                    assertEquals(parentId, ids.getFirst());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso negativo: segmento por grado sin gradeId devuelve lista vacía")
    void obtenerDestinatarios_segmentGradeWithoutGradeId_shouldReturnEmpty() {
        StepVerifier.create(broadcastService.obtenerDestinatarios("grade", null, null))
                .assertNext(ids -> assertEquals(0, ids.size()))
                .verifyComplete();

        org.mockito.Mockito.verifyNoInteractions(enrollmentClient, userClient);
    }

    @Test
    @DisplayName("Caso negativo: segmento por sección sin parámetros devuelve lista vacía")
    void obtenerDestinatarios_segmentSectionWithoutParams_shouldReturnEmpty() {
        StepVerifier.create(broadcastService.obtenerDestinatarios("section", null, null))
                .assertNext(ids -> assertEquals(0, ids.size()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso negativo: deduplica padres compartidos entre alumnos")
    void obtenerDestinatarios_shouldDeduplicateSharedParents() {
        UUID parentA = UUID.randomUUID();
        UUID studentA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();

        when(enrollmentClient.obtenerAlumnosPorSeccion(1, 2, 2026))
                .thenReturn(Mono.just(List.of(studentA, studentB)));
        when(userClient.obtenerPadresDeAlumno(studentA)).thenReturn(Mono.just(List.of(parentA)));
        when(userClient.obtenerPadresDeAlumno(studentB)).thenReturn(Mono.just(List.of(parentA)));

        StepVerifier.create(broadcastService.obtenerDestinatarios("section", 1, 2))
                .assertNext(ids -> {
                    assertEquals(1, ids.size());
                    assertEquals(parentA, ids.getFirst());
                })
                .verifyComplete();
    }
}