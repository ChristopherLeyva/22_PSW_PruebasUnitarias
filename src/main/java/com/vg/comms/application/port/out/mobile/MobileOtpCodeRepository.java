package com.vg.comms.application.port.out.mobile;

import com.vg.comms.domain.model.mobile.MobileOtpCode;
import reactor.core.publisher.Mono;

public interface MobileOtpCodeRepository {
    Mono<MobileOtpCode> save(MobileOtpCode otpCode);
    Mono<MobileOtpCode> findLatestByPhoneNumber(String phoneNumber);
    Mono<Void> invalidatePreviousCodes(String phoneNumber);
}
