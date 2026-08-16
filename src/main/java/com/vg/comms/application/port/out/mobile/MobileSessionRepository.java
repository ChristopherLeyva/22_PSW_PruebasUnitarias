package com.vg.comms.application.port.out.mobile;

import com.vg.comms.domain.model.mobile.MobileSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileSessionRepository {
    Mono<MobileSession> save(MobileSession session);
    Mono<MobileSession> findById(UUID id);
    Mono<MobileSession> findByRefreshToken(String refreshToken);
    Mono<MobileSession> findByIdAndUserId(UUID id, UUID userId);
    Flux<MobileSession> findActiveByUserId(UUID userId);
    Mono<Void> deactivateByDeviceId(UUID deviceId);
}
