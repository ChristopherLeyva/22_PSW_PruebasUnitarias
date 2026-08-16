package com.vg.comms.application.service.mobile;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.vg.comms.application.port.in.mobile.MobileAuthUseCase;
import com.vg.comms.application.port.out.mobile.MobileDeviceRepository;
import com.vg.comms.application.port.out.mobile.MobileOtpCodeRepository;
import com.vg.comms.application.port.out.mobile.MobileSessionRepository;
import com.vg.comms.domain.exception.DeviceNotRegisteredException;
import com.vg.comms.domain.exception.OtpException;
import com.vg.comms.domain.exception.SessionExpiredException;
import com.vg.comms.domain.model.mobile.MobileAuthToken;
import com.vg.comms.domain.model.mobile.MobileDevice;
import com.vg.comms.domain.model.mobile.MobileOtpCode;
import com.vg.comms.domain.model.mobile.MobileSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class MobileAuthService implements MobileAuthUseCase {

    private static final Logger log = LoggerFactory.getLogger(MobileAuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MobileOtpCodeRepository otpRepo;
    private final MobileDeviceRepository deviceRepo;
    private final MobileSessionRepository sessionRepo;
    private final MACSigner jwtSigner;
    private final long accessTokenExpMs;
    private final long refreshTokenExpHours;
    private final long otpExpMinutes;
    private final int otpMaxAttempts;

    public MobileAuthService(
            MobileOtpCodeRepository otpRepo,
            MobileDeviceRepository deviceRepo,
            MobileSessionRepository sessionRepo,
            @Value("${jwt.mobile-secret}") String jwtSecret,
            @Value("${mobile.auth.access-token-exp-ms:3600000}") long accessTokenExpMs,
            @Value("${mobile.auth.refresh-token-exp-hours:720}") long refreshTokenExpHours,
            @Value("${mobile.auth.otp-exp-minutes:5}") long otpExpMinutes,
            @Value("${mobile.auth.otp-max-attempts:3}") int otpMaxAttempts) throws Exception {
        this.otpRepo = otpRepo;
        this.deviceRepo = deviceRepo;
        this.sessionRepo = sessionRepo;
        SecretKey key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.jwtSigner = new MACSigner(key);
        this.accessTokenExpMs = accessTokenExpMs;
        this.refreshTokenExpHours = refreshTokenExpHours;
        this.otpExpMinutes = otpExpMinutes;
        this.otpMaxAttempts = otpMaxAttempts;
    }

    @Override
    @Transactional
    public Mono<Void> requestOtp(String phoneNumber) {
        String code = String.format("%06d", RANDOM.nextInt(1000000));
        String codeHash = hashCode(code);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(otpExpMinutes);

        MobileOtpCode otpCode = new MobileOtpCode(phoneNumber, codeHash, "LOGIN", otpMaxAttempts, expiresAt);

        return otpRepo.save(otpCode)
                .doOnSuccess(saved -> log.info("OTP generado para {}: {} (expira en {} min)", phoneNumber, code, otpExpMinutes))
                .then();
    }

    @Override
    @Transactional
    public Mono<MobileAuthToken> verifyOtpAndLogin(String phoneNumber, String code, String deviceName, String deviceId, String platform) {
        return otpRepo.findLatestByPhoneNumber(phoneNumber)
                .switchIfEmpty(Mono.error(new OtpException("No hay código OTP pendiente para " + phoneNumber)))
                .flatMap(otp -> {
                    if (otp.isVerified()) {
                        return Mono.<MobileDevice>error(new OtpException("El código ya fue utilizado"));
                    }
                    if (otp.isExpired()) {
                        return Mono.<MobileDevice>error(new OtpException("El código ha expirado"));
                    }
                    if (otp.isMaxAttemptsReached()) {
                        return Mono.<MobileDevice>error(new OtpException("Demasiados intentos fallidos"));
                    }
                    if (!hashCode(code).equals(otp.getCodeHash())) {
                        otp.incrementAttempts();
                        return otpRepo.save(otp).then(Mono.<MobileDevice>error(new OtpException("Código incorrecto")));
                    }
                    otp.markVerified();
                    return otpRepo.save(otp)
                            .flatMap(saved -> createOrGetDevice(phoneNumber, deviceName, deviceId, platform));
                })
                .flatMap(device -> createSessionAndToken(device.getUserId().toString(), device));
    }

    @Override
    @Transactional
    public Mono<MobileAuthToken> loginAfterDeviceCheck(UUID userId, UUID deviceId, String deviceName, String deviceIdStr, String platform, String ipAddress) {
        return deviceRepo.findByIdAndUserId(deviceId, userId)
                .switchIfEmpty(Mono.error(new DeviceNotRegisteredException("Dispositivo no registrado")))
                .flatMap(device -> {
                    device.markSeen(ipAddress);
                    return deviceRepo.save(device);
                })
                .flatMap(device -> createSessionAndToken(userId.toString(), device));
    }

    @Override
    @Transactional
    public Mono<MobileAuthToken> refreshToken(String refreshToken) {
        return sessionRepo.findByRefreshToken(refreshToken)
                .switchIfEmpty(Mono.error(new SessionExpiredException("Refresh token inválido")))
                .flatMap(session -> {
                    if (!session.isActive()) {
                        return Mono.error(new SessionExpiredException("Sesión ya cerrada"));
                    }
                    if (session.isExpired()) {
                        session.close();
                        return sessionRepo.save(session)
                                .then(Mono.error(new SessionExpiredException("Refresh token expirado")));
                    }
                    session.refresh();
                    return sessionRepo.save(session)
                            .flatMap(s -> deviceRepo.findByIdAndUserId(s.getDeviceId(), session.getUserId()))
                            .flatMap(device -> createSessionAndToken(session.getUserId().toString(), device));
                });
    }

    @Override
    @Transactional
    public Mono<Void> logout(UUID sessionId) {
        return sessionRepo.findById(sessionId)
                .flatMap(session -> {
                    session.close();
                    return sessionRepo.save(session);
                })
                .then();
    }

    @Override
    public Flux<MobileSession> getActiveSessions(UUID userId) {
        return sessionRepo.findActiveByUserId(userId);
    }

    @Override
    @Transactional
    public Mono<Void> closeSession(UUID sessionId, UUID userId) {
        return sessionRepo.findByIdAndUserId(sessionId, userId)
                .switchIfEmpty(Mono.error(new SessionExpiredException("Sesión no encontrada")))
                .flatMap(session -> {
                    session.close();
                    return sessionRepo.save(session);
                })
                .then();
    }

    @Override
    public Flux<MobileDevice> getDevices(UUID userId) {
        return deviceRepo.findByUserId(userId);
    }

    @Override
    @Transactional
    public Mono<Void> updateDevice(UUID deviceId, UUID userId, String deviceName, Boolean trusted) {
        return deviceRepo.findByIdAndUserId(deviceId, userId)
                .switchIfEmpty(Mono.error(new DeviceNotRegisteredException("Dispositivo no encontrado")))
                .flatMap(device -> {
                    if (deviceName != null) device.setDeviceName(deviceName);
                    if (trusted != null) device.setTrusted(trusted);
                    return deviceRepo.save(device);
                })
                .then();
    }

    @Override
    @Transactional
    public Mono<Void> removeDevice(UUID deviceId, UUID userId) {
        return sessionRepo.deactivateByDeviceId(deviceId)
                .then(deviceRepo.deleteByIdAndUserId(deviceId, userId));
    }

    @Override
    @Transactional
    public Mono<Void> registerPushToken(UUID deviceId, UUID userId, String pushToken) {
        return deviceRepo.findByIdAndUserId(deviceId, userId)
                .switchIfEmpty(Mono.error(new DeviceNotRegisteredException("Dispositivo no encontrado")))
                .flatMap(device -> {
                    device.setPushToken(pushToken);
                    return deviceRepo.save(device);
                })
                .then();
    }

    private Mono<MobileDevice> createOrGetDevice(String phoneNumber, String deviceName, String deviceId, String platform) {
        return deviceRepo.findByDeviceId(deviceId)
                .flatMap(existing -> {
                    existing.markSeen(null);
                    return deviceRepo.save(existing);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    MobileDevice device = new MobileDevice(
                            UUID.nameUUIDFromBytes(phoneNumber.getBytes()),
                            deviceName, deviceId, platform, null);
                    return deviceRepo.save(device);
                }));
    }

    private Mono<MobileAuthToken> createSessionAndToken(String userIdStr, MobileDevice device) {
        UUID userId = UUID.fromString(userIdStr);
        String refreshToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
        LocalDateTime refreshExp = LocalDateTime.now().plusHours(refreshTokenExpHours);

        Date now = new Date();
        Date accessExp = new Date(now.getTime() + accessTokenExpMs);

        MobileSession session = new MobileSession(userId, device.getId(), refreshToken, refreshExp, null, null);

        return sessionRepo.save(session)
                .flatMap(s -> {
                    try {
                        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                                .subject(userId.toString())
                                .claim("scope", "mobile")
                                .claim("device_id", device.getId().toString())
                                .claim("session_id", s.getId().toString())
                                .claim("device_name", device.getDeviceName())
                                .issueTime(now)
                                .expirationTime(accessExp)
                                .build();

                        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
                        signedJWT.sign(jwtSigner);
                        String accessToken = signedJWT.serialize();

                        return Mono.just(new MobileAuthToken(accessToken, refreshToken, accessTokenExpMs / 1000));
                    } catch (Exception e) {
                        return Mono.error(new RuntimeException("Error al generar JWT", e));
                    }
                });
    }

    private String hashCode(String code) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Error hashing OTP code", e);
        }
    }
}
