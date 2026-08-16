package com.vg.comms.application.service;

import com.vg.comms.application.port.out.NotificationInboxRepository;
import com.vg.comms.domain.exception.NotificationNotFoundException;
import com.vg.comms.domain.model.NotificationInbox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("InboxService (bandeja de notificaciones)")
class InboxServiceTest {

    @Mock
    private NotificationInboxRepository inboxRepo;

    private InboxService inboxService;
    private final UUID userId = UUID.randomUUID();
    private final UUID inboxId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        inboxService = new InboxService(inboxRepo);
    }

    @Test
    @DisplayName("Caso positivo: devuelve la bandeja paginada del usuario")
    void obtenerBandeja_shouldReturnPaginatedInbox() {
        when(inboxRepo.findByRecipientUserIdPaginated(userId, 20, 0))
                .thenReturn(Flux.just(createInbox(UUID.randomUUID()), createInbox(UUID.randomUUID())));

        StepVerifier.create(inboxService.obtenerBandeja(userId, null, null))
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: respeta límite y offset personalizados")
    void obtenerBandeja_shouldRespectCustomPagination() {
        when(inboxRepo.findByRecipientUserIdPaginated(userId, 10, 30))
                .thenReturn(Flux.just(createInbox(UUID.randomUUID())));

        StepVerifier.create(inboxService.obtenerBandeja(userId, 10, 30))
                .expectNextCount(1)
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso negativo: usuario sin notificaciones recibe bandeja vacía")
    void obtenerBandeja_shouldReturnEmptyWhenNoInbox() {
        when(inboxRepo.findByRecipientUserIdPaginated(userId, 20, 0)).thenReturn(Flux.empty());

        StepVerifier.create(inboxService.obtenerBandeja(userId, null, null))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: marca todas las notificaciones como leídas")
    void marcarTodasLeidas_shouldReturnAffectedRowCount() {
        when(inboxRepo.markAllAsReadByUserId(userId)).thenReturn(Mono.just(3));

        StepVerifier.create(inboxService.marcarTodasLeidas(userId))
                .assertNext(count -> assertEquals(3, count))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: marca como leída una notificación del propio usuario")
    void marcarLeida_shouldMarkNotificationAsRead() {
        NotificationInbox inbox = createInbox(inboxId);
        inbox.setIsRead(false);

        when(inboxRepo.findById(inboxId)).thenReturn(Mono.just(inbox));
        when(inboxRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(inboxService.marcarLeida(inboxId, userId))
                .assertNext(updated -> {
                    assertEquals(inboxId, updated.getId());
                    assertTrue(updated.getIsRead());
                    assertNotNull(updated.getReadAt());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: no puede leer notificaciones de otro usuario")
    void marcarLeida_shouldFailWhenNotificationBelongsToAnotherUser() {
        NotificationInbox inbox = createInbox(inboxId);
        inbox.setRecipientUserId(UUID.randomUUID());

        when(inboxRepo.findById(inboxId)).thenReturn(Mono.just(inbox));

        StepVerifier.create(inboxService.marcarLeida(inboxId, userId))
                .expectError(NotificationNotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso excepción: notificación inexistente lanza excepción")
    void marcarLeida_shouldFailWhenInboxNotFound() {
        when(inboxRepo.findById(inboxId)).thenReturn(Mono.empty());

        StepVerifier.create(inboxService.marcarLeida(inboxId, userId))
                .expectError(NotificationNotFoundException.class)
                .verify();
    }

    private NotificationInbox createInbox(UUID id) {
        NotificationInbox n = new NotificationInbox();
        n.setId(id);
        n.setRecipientUserId(userId);
        n.setSenderUserId(userId);
        n.setPlantillaId("TPL_001");
        n.setTitle("Test");
        n.setBody("Body");
        n.setChannel("web");
        n.setIsRead(false);
        n.setCreatedAt(LocalDateTime.now());
        return n;
    }
}