package com.vg.comms.application.port.in.dto;

import java.util.UUID;

public class SendResponse {

    private UUID notificationId;
    private String status;
    private String message;

    public SendResponse() {}

    public SendResponse(UUID notificationId, String status, String message) {
        this.notificationId = notificationId;
        this.status = status;
        this.message = message;
    }

    public UUID getNotificationId() { return notificationId; }
    public void setNotificationId(UUID notificationId) { this.notificationId = notificationId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
