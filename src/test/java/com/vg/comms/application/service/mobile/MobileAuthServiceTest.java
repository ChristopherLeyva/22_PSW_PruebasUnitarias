package com.vg.comms.application.service.mobile;

import com.vg.comms.application.port.out.mobile.MobileDeviceRepository;
import com.vg.comms.application.port.out.mobile.MobileOtpCodeRepository;
import com.vg.comms.application.port.out.mobile.MobileSessionRepository;
import com.vg.comms.domain.exception.DeviceNotRegisteredException;
import com.vg.comms.domain.exception.OtpException;
import com.vg.comms.domain.exception.SessionExpiredException;
import com.vg.comms.domain.model.mobile.MobileDevice;
import com.vg.comms.domain.model.mobile.MobileOtpCode;
import com.vg.comms.domain.model.mobile.MobileSession;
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
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("MobileAuthService (autenticación móvil con OTP)")
class MobileAuthServiceTest {

    private static final String PHONE = "+51999888777";
    private static final String SECRET = "secreto-test-de-pruebas-unitarias-01";

    @Mock
    private MobileOtpCodeRepository otpRepo;
    @Mock
    private MobileDeviceRepository deviceRepo;
    @Mock
    private MobileSessionRepository sessionRepo;

    private MobileAuthService authService;

    @Captor
    private ArgumentCaptor<MobileOtpCode> otpCaptor;
    @Captor
    private ArgumentCaptor<MobileDevice> deviceCaptor;
    @Captor
    private ArgumentCaptor<MobileSession> sessionCaptor;

    @BeforeEach
    void setUp() throws Exception {
        authService = new MobileAuthService(otpRepo, deviceRepo, sessionRepo,
                SECRET, 3600000L, 720L, 5L, 3);
    }

    @Test
    @DisplayName("Caso positivo: requestOtp genera y persiste un OTP vigente de 6 dígitos")
    void requestOtp_shouldPersistValidOtp() {
        when(otpRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.requestOtp(PHONE))
                .verifyComplete();

        verify(otpRepo).save(otpCaptor.capture());
        MobileOtpCode saved = otpCaptor.getValue();
        assertEquals(PHONE, saved.getPhoneNumber());
        assertEquals("LOGIN", saved.getPurpose());
        assertEquals(64, saved.getCodeHash().length());
        assertFalse(saved.isExpired());
        assertEquals(0, saved.getAttempts());
    }

    @Test
    @DisplayName("Caso positivo: OTP correcto completa el login y entrega token JWT")
    void verifyOtpAndLogin_correctCode_shouldReturnToken() {
        MobileOtpCode otp = new MobileOtpCode(PHONE, sha256("123456"), "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.just(otp));
        when(otpRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(deviceRepo.findByDeviceId("dev-1")).thenReturn(Mono.empty());
        when(deviceRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(sessionRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "123456", "iPhone", "dev-1", "ios"))
                .assertNext(token -> {
                    assertNotNull(token.getAccessToken());
                    assertNotNull(token.getRefreshToken());
                    assertEquals("Bearer", token.getTokenType());
                    assertTrue(token.getExpiresIn() > 0);
                })
                .verifyComplete();

        assertTrue(otp.isVerified());

        verify(deviceRepo).save(deviceCaptor.capture());
        assertEquals("dev-1", deviceCaptor.getValue().getDeviceId());

        verify(sessionRepo).save(sessionCaptor.capture());
        assertEquals(UUID.nameUUIDFromBytes(PHONE.getBytes()), sessionCaptor.getValue().getUserId());
        assertTrue(sessionCaptor.getValue().isActive());
    }

    @Test
    @DisplayName("Caso excepción: no hay OTP pendiente lanza OtpException")
    void verifyOtpAndLogin_noPendingOtp_shouldFail() {
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.empty());

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "123456", "iPhone", "dev-1", "ios"))
                .expectError(OtpException.class)
                .verify();

        verify(deviceRepo, never()).save(any());
    }

    @Test
    @DisplayName("Caso excepción: código incorrecto incrementa intentos y lanza OtpException")
    void verifyOtpAndLogin_wrongCode_shouldIncrementAttemptsAndFail() {
        MobileOtpCode otp = new MobileOtpCode(PHONE, sha256("123456"), "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.just(otp));
        when(otpRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "000000", "iPhone", "dev-1", "ios"))
                .expectError(OtpException.class)
                .verify();

        verify(otpRepo).save(otpCaptor.capture());
        assertEquals(1, otpCaptor.getValue().getAttempts());
        assertFalse(otpCaptor.getValue().isVerified());
    }

    @Test
    @DisplayName("Caso excepción: OTP vencido lanza OtpException")
    void verifyOtpAndLogin_expiredOtp_shouldFail() {
        MobileOtpCode otp = new MobileOtpCode(PHONE, sha256("123456"), "LOGIN", 3,
                LocalDateTime.now().minusMinutes(1));
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.just(otp));

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "123456", "iPhone", "dev-1", "ios"))
                .expectError(OtpException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso excepción: OTP ya utilizado lanza OtpException")
    void verifyOtpAndLogin_alreadyUsedOtp_shouldFail() {
        MobileOtpCode otp = new MobileOtpCode(PHONE, sha256("123456"), "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));
        otp.markVerified();
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.just(otp));

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "123456", "iPhone", "dev-1", "ios"))
                .expectError(OtpException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso excepción: superar intentos máximos bloquea el login")
    void verifyOtpAndLogin_maxAttemptsReached_shouldFail() {
        MobileOtpCode otp = new MobileOtpCode(PHONE, sha256("123456"), "LOGIN", 3,
                LocalDateTime.now().plusMinutes(5));
        otp.setAttempts(3);
        when(otpRepo.findLatestByPhoneNumber(PHONE)).thenReturn(Mono.just(otp));

        StepVerifier.create(authService.verifyOtpAndLogin(PHONE, "123456", "iPhone", "dev-1", "ios"))
                .expectError(OtpException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso positivo: refreshToken válido entrega un nuevo access token")
    void refreshToken_validSession_shouldReturnToken() {
        UUID userId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        MobileSession session = new MobileSession(userId, deviceId, "refresh-abc",
                LocalDateTime.now().plusHours(1), null, null);
        MobileDevice device = new MobileDevice(userId, "Pixel", "dev-1", "android", null);

        when(sessionRepo.findByRefreshToken("refresh-abc")).thenReturn(Mono.just(session));
        when(sessionRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(deviceRepo.findByIdAndUserId(deviceId, userId)).thenReturn(Mono.just(device));

        StepVerifier.create(authService.refreshToken("refresh-abc"))
                .assertNext(token -> {
                    assertNotNull(token.getAccessToken());
                    assertEquals("Bearer", token.getTokenType());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: refresh token inexistente lanza SessionExpiredException")
    void refreshToken_invalidToken_shouldFail() {
        when(sessionRepo.findByRefreshToken("no-existe")).thenReturn(Mono.empty());

        StepVerifier.create(authService.refreshToken("no-existe"))
                .expectError(SessionExpiredException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso excepción: sesión vencida durante refresh se cierra y rechaza")
    void refreshToken_expiredSession_shouldCloseAndFail() {
        MobileSession session = new MobileSession(UUID.randomUUID(), UUID.randomUUID(), "refresh-venc",
                LocalDateTime.now().minusMinutes(1), null, null);
        when(sessionRepo.findByRefreshToken("refresh-venc")).thenReturn(Mono.just(session));
        when(sessionRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.refreshToken("refresh-venc"))
                .expectError(SessionExpiredException.class)
                .verify();

        verify(sessionRepo).save(sessionCaptor.capture());
        assertFalse(sessionCaptor.getValue().isActive());
    }

    @Test
    @DisplayName("Caso positivo: login por dispositivo registrado devuelve token")
    void loginAfterDeviceCheck_registeredDevice_shouldReturnToken() {
        UUID userId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        MobileDevice device = new MobileDevice(userId, "iPhone", "dev-1", "ios", "10.0.0.1");

        when(deviceRepo.findByIdAndUserId(deviceId, userId)).thenReturn(Mono.just(device));
        when(deviceRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(sessionRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.loginAfterDeviceCheck(userId, deviceId, "iPhone", "dev-1", "ios", "10.0.0.2"))
                .assertNext(token -> assertNotNull(token.getAccessToken()))
                .verifyComplete();

        verify(deviceRepo).save(deviceCaptor.capture());
        assertEquals("10.0.0.2", deviceCaptor.getValue().getIpAddress());
    }

    @Test
    @DisplayName("Caso excepción: dispositivo no registrado lanza DeviceNotRegisteredException")
    void loginAfterDeviceCheck_unregisteredDevice_shouldFail() {
        when(deviceRepo.findByIdAndUserId(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(authService.loginAfterDeviceCheck(
                        UUID.randomUUID(), UUID.randomUUID(), "iPhone", "dev-9", "ios", null))
                .expectError(DeviceNotRegisteredException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso positivo: logout cierra la sesión activa")
    void logout_shouldCloseActiveSession() {
        MobileSession session = new MobileSession(UUID.randomUUID(), UUID.randomUUID(), "rt",
                LocalDateTime.now().plusHours(1), null, null);
        when(sessionRepo.findById(session.getId())).thenReturn(Mono.just(session));
        when(sessionRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.logout(session.getId()))
                .verifyComplete();

        verify(sessionRepo).save(sessionCaptor.capture());
        assertFalse(sessionCaptor.getValue().isActive());
    }

    @Test
    @DisplayName("Caso negativo: logout de sesión inexistente no lanza error")
    void logout_nonExistentSession_shouldCompleteSilently() {
        when(sessionRepo.findById(any())).thenReturn(Mono.empty());

        StepVerifier.create(authService.logout(UUID.randomUUID()))
                .verifyComplete();

        verify(sessionRepo, never()).save(any());
    }

    @Test
    @DisplayName("Caso positivo: registerPushToken asocia el token push al dispositivo")
    void registerPushToken_validDevice_shouldAssociateToken() {
        UUID userId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        MobileDevice device = new MobileDevice(userId, "iPhone", "dev-1", "ios", null);

        when(deviceRepo.findByIdAndUserId(deviceId, userId)).thenReturn(Mono.just(device));
        when(deviceRepo.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.registerPushToken(deviceId, userId, "expo-token-123"))
                .verifyComplete();

        verify(deviceRepo).save(deviceCaptor.capture());
        assertEquals("expo-token-123", deviceCaptor.getValue().getPushToken());
    }

    @Test
    @DisplayName("Caso excepción: desvincular push de un dispositivo no registrado lanza error")
    void registerPushToken_unregisteredDevice_shouldFail() {
        when(deviceRepo.findByIdAndUserId(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(authService.registerPushToken(UUID.randomUUID(), UUID.randomUUID(), "tok"))
                .expectError(DeviceNotRegisteredException.class)
                .verify();
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}