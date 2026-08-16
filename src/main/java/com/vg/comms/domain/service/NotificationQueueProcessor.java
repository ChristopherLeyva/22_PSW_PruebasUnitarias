package com.vg.comms.domain.service;

import com.vg.comms.domain.model.NotificationQueue;
import com.vg.comms.application.port.out.NotificationQueueRepository;
import com.vg.comms.application.port.out.PushNotificationSender;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class NotificationQueueProcessor {

    private static final Logger log = LoggerFactory.getLogger(NotificationQueueProcessor.class);

    private final NotificationQueueRepository queueRepo;
    private final PushNotificationSender pushSender;
    private final AtomicLong queueDepth = new AtomicLong(0);

    public NotificationQueueProcessor(NotificationQueueRepository queueRepo, PushNotificationSender pushSender, MeterRegistry meterRegistry) {
        this.queueRepo = queueRepo;
        this.pushSender = pushSender;
        Gauge.builder("notification.queue.depth", queueDepth, AtomicLong::get)
                .description("Profundidad actual de la cola de notificaciones")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${queue.processor.interval:30000}")
    public void processPendingQueue() {
        queueRepo.findPendingForRetry("PENDING", 50)
                .doOnComplete(() -> log.debug("Cola de notificaciones vacía"))
                .flatMap(this::processItem, 5)
                .timeout(Duration.ofSeconds(15))
                .doOnError(e -> log.error("Error procesando cola de notificaciones", e))
                .subscribe(
                        null,
                        e -> log.error("Falló el procesamiento de cola", e),
                        () -> log.debug("Ciclo de cola completado")
                );
    }

    private Mono<Void> processItem(NotificationQueue item) {
        String canal = item.getCanal() != null ? item.getCanal().toUpperCase() : "";
        boolean isPush = "EXTERNO".equals(canal) || "AMBOS".equals(canal);

        if (isPush) {
            return sendPushAndMark(item);
        }

        return markSent(item);
    }

    private Mono<Void> sendPushAndMark(NotificationQueue item) {
        String title = extractTitle(item);
        String body = item.getPlantillaId() != null ? item.getPlantillaId() : "Notificación";

        return pushSender.sendPush(item.getDestinatarioId(), title, body)
                .flatMap(sentCount -> {
                    if (sentCount > 0) {
                        log.info("Push enviado para notificación {} a {} dispositivos", item.getId(), sentCount);
                        return markSent(item);
                    }
                    log.warn("No se pudo enviar push para notificación {} (sin dispositivos registrados)", item.getId());
                    return markSent(item);
                })
                .onErrorResume(e -> {
                    log.error("Error enviando push para notificación {}: {}", item.getId(), e.getMessage());
                    return handleError(item, e);
                });
    }

    private String extractTitle(NotificationQueue item) {
        if (item.getVariables() != null && !item.getVariables().isBlank()) {
            try {
                String vars = item.getVariables();
                int titleIdx = vars.indexOf("\"titulo\"");
                if (titleIdx != -1) {
                    int colon = vars.indexOf(':', titleIdx);
                    int start = vars.indexOf('"', colon + 1);
                    int end = vars.indexOf('"', start + 1);
                    if (start != -1 && end != -1) {
                        return vars.substring(start + 1, end);
                    }
                }
            } catch (Exception e) {
                log.warn("No se pudo extraer título de variables: {}", e.getMessage());
            }
        }
        return "Nueva notificación";
    }

    private Mono<Void> markSent(NotificationQueue item) {
        item.setStatus("SENT");
        item.setUpdatedAt(LocalDateTime.now());
        return queueRepo.save(item).then()
                .doOnSuccess(v -> log.debug("Notificación {} marcada como SENT", item.getId()));
    }

    private Mono<Void> handleError(NotificationQueue item, Throwable e) {
        item.setLastError(e.getMessage());
        item.setRetryCount(item.getRetryCount() + 1);
        item.setUpdatedAt(LocalDateTime.now());
        if (item.getRetryCount() >= item.getMaxRetries()) {
            item.setStatus("FAILED");
            log.warn("Notificación {} agotó reintentos, marcada como FAILED", item.getId());
        }
        return queueRepo.save(item).then();
    }
}
