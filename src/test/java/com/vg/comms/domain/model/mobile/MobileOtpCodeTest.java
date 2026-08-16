package com.vg.comms.domain.model.mobile;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MobileOtpCode (dominio)")
class MobileOtpCodeTest {

    @Test
    @DisplayName("Caso positivo: un código recién generado está vigente y sin intentos")
    void newOtpCode_shouldBeActiveAndZeroAttempts() {
        MobileOtpCode otp = new MobileOtpCode("+51999888777", "hash", "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));

        assertFalse(otp.isExpired());
        assertFalse(otp.isMaxAttemptsReached());
        assertEquals(0, otp.getAttempts());
        assertFalse(otp.isVerified());
    }

    @Test
    @DisplayName("Caso negativo: un código con fecha pasada está vencido")
    void expiredOtpCode_shouldBeConsideredExpired() {
        MobileOtpCode otp = new MobileOtpCode("+51999888777", "hash", "LOGIN", 3,
                LocalDateTime.now().minusMinutes(1));

        assertTrue(otp.isExpired());
    }

    @Test
    @DisplayName("Caso límite: al alcanzar el máximo de intentos, el código se bloquea")
    void otpAtMaxAttempts_shouldBeBlocked() {
        MobileOtpCode otp = new MobileOtpCode("+51999888777", "hash", "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));

        otp.incrementAttempts();
        otp.incrementAttempts();
        otp.incrementAttempts();

        assertEquals(3, otp.getAttempts());
        assertTrue(otp.isMaxAttemptsReached());
    }

    @Test
    @DisplayName("Caso positivo: markVerified marca el código como verificado con fecha")
    void markVerified_shouldSetVerifiedFlagAndTimestamp() {
        MobileOtpCode otp = new MobileOtpCode("+51999888777", "hash", "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));

        otp.markVerified();

        assertTrue(otp.isVerified());
        assertNotNull(otp.getVerifiedAt());
    }
}