package com.vg.comms.application.port.out.mobile;

import com.vg.comms.domain.model.mobile.MobileDevice;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileDeviceRepository {
    Mono<MobileDevice> save(MobileDevice device);
    Mono<MobileDevice> findById(UUID id);
    Mono<MobileDevice> findByDeviceId(String deviceId);
    Flux<MobileDevice> findByUserId(UUID userId);
    Mono<MobileDevice> findByIdAndUserId(UUID id, UUID userId);
    Mono<Void> deleteByIdAndUserId(UUID id, UUID userId);
}
