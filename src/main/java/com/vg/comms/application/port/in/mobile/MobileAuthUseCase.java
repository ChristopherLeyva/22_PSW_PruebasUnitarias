package com.vg.comms.application.port.in.mobile;

import com.vg.comms.domain.model.mobile.MobileAuthToken;
import com.vg.comms.domain.model.mobile.MobileDevice;
import com.vg.comms.domain.model.mobile.MobileSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface MobileAuthUseCase {

    Mono<Void> requestOtp(String phoneNumber);

    Mono<MobileAuthToken> verifyOtpAndLogin(String phoneNumber, String code, String deviceName, String deviceId, String platform);

    Mono<MobileAuthToken> refreshToken(String refreshToken);

    Mono<Void> logout(UUID sessionId);

    Flux<MobileSession> getActiveSessions(UUID userId);

    Mono<Void> closeSession(UUID sessionId, UUID userId);

    Flux<MobileDevice> getDevices(UUID userId);

    Mono<Void> updateDevice(UUID deviceId, UUID userId, String deviceName, Boolean trusted);

    Mono<Void> removeDevice(UUID deviceId, UUID userId);

    Mono<Void> registerPushToken(UUID deviceId, UUID userId, String pushToken);

    Mono<MobileAuthToken> loginAfterDeviceCheck(UUID userId, UUID deviceId, String deviceName, String deviceIdStr, String platform, String ipAddress);
}
