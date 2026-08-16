package com.vg.comms.domain.service;

import com.vg.comms.application.port.out.NotificationQueueRepository;
import com.vg.comms.application.port.out.PushNotificationSender;
import com.vg.comms.domain.model.NotificationQueue;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atMostOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("NotificationQueueProcessor (procesamiento de cola)")
class NotificationQueueProcessorTest {

    @Mock
    private NotificationQueueRepository queueRepo;
    @Mock
    private PushNotificationSender pushSender;

    @Captor
    private ArgumentCaptor<NotificationQueue> queueCaptor;

    private NotificationQueueProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new NotificationQueueProcessor(queueRepo, pushSender, new SimpleMeterRegistry());
        when(queueRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
    }

    @Test
    @DisplayName("Caso positivo: canal web se marca SENT sin push")
    void processPendingQueue_channelWeb_shouldMarkSentWithoutPush() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "web", "TPL_001", null, "normal");
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));

        processor.processPendingQueue();

        verify(pushSender, never()).sendPush(any(), anyString(), anyString());
        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("SENT", queueCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("Caso positivo: canal externo envía push y marca SENT")
    void processPendingQueue_channelExterno_shouldSendPushAndMarkSent() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "externo", "TPL_009", null, "normal");
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));
        when(pushSender.sendPush(eq(item.getDestinatarioId()), anyString(), eq("TPL_009")))
                .thenReturn(Mono.just(1));

        processor.processPendingQueue();

        verify(pushSender).sendPush(eq(item.getDestinatarioId()), anyString(), eq("TPL_009"));
        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("SENT", queueCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("Caso negativo: extrae el título desde las variables en JSON para el push")
    void processPendingQueue_shouldExtractTitleFromVariablesJson() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "externo", "TPL_009",
                "{\"titulo\":\"Comunicado importante\"}", "urgente");
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));
        when(pushSender.sendPush(eq(item.getDestinatarioId()), eq("Comunicado importante"), eq("TPL_009")))
                .thenReturn(Mono.just(2));

        processor.processPendingQueue();

        verify(pushSender).sendPush(eq(item.getDestinatarioId()),
                eq("Comunicado importante"), eq("TPL_009"));
    }

    @Test
    @DisplayName("Caso excepción: error de push sin reintentos disponibles marca FAILED")
    void processPendingQueue_pushError_shouldMarkFailedWhenRetriesExhausted() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "externo", "TPL_009", null, "normal");
        item.setRetryCount(2);
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));
        when(pushSender.sendPush(any(), any(), any())).thenReturn(Mono.error(new RuntimeException("red caída")));

        processor.processPendingQueue();

        verify(queueRepo, atMostOnce()).save(queueCaptor.capture());
        assertEquals("FAILED", queueCaptor.getValue().getStatus());
        assertEquals(3, queueCaptor.getValue().getRetryCount());
    }

    @Test
    @DisplayName("Caso excepción: error de push con reintentos disponibles mantiene PENDING")
    void processPendingQueue_pushError_shouldKeepPendingWhenRetriesAvailable() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "externo", "TPL_009", null, "normal");
        item.setRetryCount(0);
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));
        when(pushSender.sendPush(any(), any(), any())).thenReturn(Mono.error(new RuntimeException("red caída")));

        processor.processPendingQueue();

        verify(queueRepo).save(queueCaptor.capture());
        assertEquals("PENDING", queueCaptor.getValue().getStatus());
        assertEquals(1, queueCaptor.getValue().getRetryCount());
    }

    @Test
    @DisplayName("Caso negativo: cola vacía no provoca ninguna escritura")
    void processPendingQueue_emptyQueue_shouldDoNothing() {
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.empty());

        processor.processPendingQueue();

        verify(queueRepo, never()).save(any());
    }
}