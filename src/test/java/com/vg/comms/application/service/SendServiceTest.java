package com.vg.comms.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vg.comms.application.port.in.dto.SendGroupedRequest;
import com.vg.comms.application.port.in.dto.SendRequest;
import com.vg.comms.application.port.out.NotificationHistoryRepository;
import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.application.port.out.NotificationQueueRepository;
import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.application.port.out.UserServiceClient;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.vg.comms.domain.model.NotificationHistory;
import com.vg.comms.domain.model.NotificationInbox;
import com.vg.comms.domain.model.NotificationQueue;
import com.vg.comms.domain.model.NotificationTemplate;
import com.vg.comms.domain.service.TemplateRenderer;
import com.vg.comms.domain.service.TemplateVariableResolver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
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
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SendService (envío de notificaciones)")
class SendServiceTest {

    @Mock
    private NotificationTemplateRepository templateRepo;
    @Mock
    private NotificationInboxRepository inboxRepo;
    @Mock
    private NotificationHistoryRepository historyRepo;
    @Mock
    private NotificationQueueRepository queueRepo;
    @Mock
    private UserServiceClient userClient;
    @Mock
    private TemplateVariableResolver variableResolver;

    private final TemplateRenderer renderer = new TemplateRenderer();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private SendService sendService;

    @Captor
    private ArgumentCaptor<NotificationInbox> inboxCaptor;
    @Captor
    private ArgumentCaptor<NotificationQueue> queueCaptor;

    private final UUID userId = UUID.randomUUID();
    private final NotificationTemplate template = createTemplate();
    private final SendRequest validRequest = createValidRequest();

    @BeforeEach
    void setUp() {
        sendService = new SendService(templateRepo, inboxRepo, historyRepo, queueRepo,
                renderer, variableResolver, userClient, objectMapper, meterRegistry);
        ReflectionTestUtils.setField(sendService, "self", sendService);
        when(variableResolver.resolve(any(), any(), any())).thenAnswer(inv -> {
            Map<String, String> vars = inv.getArgument(2);
            return Mono.just(vars != null ? new HashMap<>(vars) : new HashMap<>());
        });
    }

    @Test
    @DisplayName("Caso positivo: envía una notificación web y la persiste en inbox e historial")
    void send_shouldSendAndPersistInboxAndHistory() {
        when(userClient.validarUsuario(userId)).thenReturn(Mono.just(true));
        when(templateRepo.findByCode("TPL_001")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> {
            NotificationInbox saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return Mono.just(saved);
        });
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> {
                    assertEquals("SENT", response.getStatus());
                    assertNotNull(response.getNotificationId());
                    assertEquals("Notificación enviada correctamente", response.getMessage());
                })
                .verifyComplete();

        verify(inboxRepo).save(inboxCaptor.capture());
        assertEquals(userId, inboxCaptor.getValue().getRecipientUserId());
        assertEquals("TPL_001", inboxCaptor.getValue().getPlantillaId());
        assertEquals("web", inboxCaptor.getValue().getChannel());
        assertTrue(inboxCaptor.getValue().getTitle().startsWith("Bienvenido"));
    }

    @Test
    @DisplayName("Caso positivo: la clave de idempotencia evita duplicados")
    void send_shouldReturnExistingWhenIdempotencyKeyAlreadyProcessed() {
        SendRequest request = createValidRequest();
        request.setIdempotencyKey("dup-key-123");

        NotificationInbox existing = new NotificationInbox();
        existing.setId(UUID.randomUUID());
        existing.setRecipientUserId(userId);
        existing.setPlantillaId("TPL_001");

        when(inboxRepo.findByIdempotencyKey("dup-key-123")).thenReturn(Mono.just(existing));

        StepVerifier.create(sendService.send(request))
                .assertNext(response -> {
                    assertEquals(existing.getId(), response.getNotificationId());
                    assertEquals("SENT", response.getStatus());
                    assertEquals("Notificación ya procesada (duplicado)", response.getMessage());
                })
                .verifyComplete();

        verify(templateRepo, never()).findByCode(any());
    }

    @Test
    @DisplayName("Caso tolerante: si el usuario no existe en user-service, continúa el envío")
    void send_shouldProceedWhenUserDoesNotExist() {
        when(userClient.validarUsuario(userId)).thenReturn(Mono.just(false));
        when(templateRepo.findByCode("TPL_001")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenReturn(Mono.just(new NotificationInbox()));
        when(historyRepo.save(any())).thenReturn(Mono.just(new NotificationHistory()));

        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: plantilla inexistente lanza TemplateNotFoundException")
    void send_shouldFailWhenTemplateDoesNotExist() {
        when(userClient.validarUsuario(userId)).thenReturn(Mono.just(true));
        when(templateRepo.findByCode("TPL_001")).thenReturn(Mono.empty());

        StepVerifier.create(sendService.send(validRequest))
                .expectError(TemplateNotFoundException.class)
                .verify();

        verify(inboxRepo, never()).save(any());
    }

    @Test
    @DisplayName("Caso positivo: canal externo encola la notificación para push")
    void send_shouldQueueWhenCanalIsExterno() {
        SendRequest request = createValidRequest();
        request.setCanal("externo");
        request.setPrioridad("urgente");

        when(userClient.validarUsuario(userId)).thenReturn(Mono.just(true));
        when(templateRepo.findByCode("TPL_001")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(queueRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(sendService.send(request))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("externo", queueCaptor.getValue().getCanal());
        assertEquals("urgente", queueCaptor.getValue().getPrioridad());
        assertEquals("PENDING", queueCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("Caso negativo: canal web no debe encolar para push")
    void send_shouldNotQueueWhenCanalIsWeb() {
        when(userClient.validarUsuario(userId)).thenReturn(Mono.just(true));
        when(templateRepo.findByCode("TPL_001")).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(sendService.send(validRequest))
                .assertNext(response -> assertEquals("SENT", response.getStatus()))
                .verifyComplete();

        verify(queueRepo, never()).save(any());
    }

    @Test
    @DisplayName("Caso positivo: envío agrupado con todas las notificaciones exitosas")
    void sendGrouped_shouldReturnSentWhenAllSucceed() {
        when(userClient.validarUsuario(any())).thenReturn(Mono.just(true));
        when(templateRepo.findByCode(any())).thenReturn(Mono.just(template));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        SendGroupedRequest grouped = new SendGroupedRequest();
        grouped.setNotifications(List.of(createValidRequest(), createValidRequest()));

        StepVerifier.create(sendService.sendGrouped(grouped))
                .assertNext(response -> {
                    assertEquals("SENT", response.getStatus());
                    assertEquals("2 de 2 notificaciones enviadas", response.getMessage());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: envío agrupado falla parcialmente y devuelve PARTIAL")
    void sendGrouped_shouldReturnPartialWhenSomeFail() {
        when(userClient.validarUsuario(any())).thenReturn(Mono.just(true));
        when(templateRepo.findByCode(any()))
                .thenReturn(Mono.just(template))
                .thenReturn(Mono.empty());
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        SendGroupedRequest grouped = new SendGroupedRequest();
        grouped.setNotifications(List.of(createValidRequest(), createValidRequest()));

        StepVerifier.create(sendService.sendGrouped(grouped))
                .assertNext(response -> {
                    assertEquals("PARTIAL", response.getStatus());
                    assertEquals("1 de 2 notificaciones enviadas", response.getMessage());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: obtiene historial paginado del destinatario")
    void getHistory_shouldReturnPaginatedHistory() {
        NotificationHistory h1 = createHistory("TPL_001", "Bienvenido");
        NotificationHistory h2 = createHistory("TPL_002", "Recordatorio");

        when(historyRepo.findByDestinatarioIdPaginated(userId, 0, 20)).thenReturn(Flux.just(h1, h2));
        when(historyRepo.countByDestinatarioId(userId)).thenReturn(Mono.just(2L));

        StepVerifier.create(sendService.getHistory(userId, 0, 20))
                .assertNext(response -> {
                    assertEquals(0, response.getNumber());
                    assertEquals(20, response.getSize());
                    assertEquals(2L, response.getTotalElements());
                    assertEquals(1, response.getTotalPages());
                    assertEquals(2, response.getContent().size());
                    assertEquals("Bienvenido", response.getContent().get(0).getTitulo());
                })
                .verifyComplete();
    }

    private NotificationTemplate createTemplate() {
        NotificationTemplate t = new NotificationTemplate();
        t.setCode("TPL_001");
        t.setSubject("Bienvenido {nombre}");
        t.setBodyTemplate("Hola {nombre}, bienvenido al sistema.");
        t.setEventName("BIENVENIDA");
        t.setIsActive(true);
        return t;
    }

    private SendRequest createValidRequest() {
        SendRequest r = new SendRequest();
        r.setDestinatarioId(userId);
        r.setSenderUserId(userId);
        r.setCanal("web");
        r.setPlantillaId("TPL_001");
        r.setVariables(Map.of("nombre", "Carlos"));
        r.setPrioridad("normal");
        return r;
    }

    private NotificationHistory createHistory(String plantilla, String titulo) {
        NotificationHistory h = new NotificationHistory();
        h.setId(UUID.randomUUID());
        h.setDestinatarioId(userId);
        h.setSenderUserId(userId);
        h.setCanal("web");
        h.setPlantillaId(plantilla);
        h.setTitle(titulo);
        h.setBody(titulo + " body");
        h.setStatus("SENT");
        h.setSentAt(LocalDateTime.now());
        return h;
    }
}