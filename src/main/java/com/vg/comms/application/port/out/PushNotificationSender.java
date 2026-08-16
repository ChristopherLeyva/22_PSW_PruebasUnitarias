package com.vg.comms.application.port.out;

import reactor.core.publisher.Mono;

import java.util.UUID;

public interface PushNotificationSender {
    Mono<Integer> sendPush(UUID userId, String title, String body);
}
