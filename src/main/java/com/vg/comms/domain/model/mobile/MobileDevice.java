package com.vg.comms.domain.model.mobile;

import java.time.LocalDateTime;
import java.util.UUID;

public class MobileDevice {

    private UUID id;
    private UUID userId;
    private String deviceName;
    private String deviceId;
    private String platform;
    private String pushToken;
    private String ipAddress;
    private boolean trusted;
    private LocalDateTime firstSeenAt;
    private LocalDateTime lastSeenAt;
    private LocalDateTime createdAt;

    public MobileDevice() {}

    public MobileDevice(UUID userId, String deviceName, String deviceId, String platform, String ipAddress) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.deviceName = deviceName;
        this.deviceId = deviceId;
        this.platform = platform;
        this.ipAddress = ipAddress;
        this.trusted = false;
        this.firstSeenAt = LocalDateTime.now();
        this.lastSeenAt = LocalDateTime.now();
        this.createdAt = LocalDateTime.now();
    }

    public boolean isNewDevice() {
        return firstSeenAt.equals(lastSeenAt);
    }

    public void markSeen(String ipAddress) {
        this.lastSeenAt = LocalDateTime.now();
        if (ipAddress != null) this.ipAddress = ipAddress;
    }

    public void setTrusted(boolean trusted) { this.trusted = trusted; }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getPushToken() { return pushToken; }
    public void setPushToken(String pushToken) { this.pushToken = pushToken; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public boolean isTrusted() { return trusted; }
    public LocalDateTime getFirstSeenAt() { return firstSeenAt; }
    public void setFirstSeenAt(LocalDateTime firstSeenAt) { this.firstSeenAt = firstSeenAt; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
