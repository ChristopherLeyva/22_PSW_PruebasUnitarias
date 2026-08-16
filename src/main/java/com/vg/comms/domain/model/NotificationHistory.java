package com.vg.comms.domain.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("notification_history")
public class NotificationHistory {

    @Id
    private UUID id;

    @Column("queue_id")
    private UUID queueId;

    @Column("destinatario_id")
    private UUID destinatarioId;

    @Column("sender_user_id")
    private UUID senderUserId;

    @Column("canal")
    private String canal;

    @Column("plantilla_id")
    private String plantillaId;

    @Column("variables")
    private String variables;

    @Column("title")
    private String title;

    @Column("body")
    private String body;

    @Column("status")
    private String status;

    @Column("channel_status")
    private String channelStatus;

    @Column("error_message")
    private String errorMessage;

    @Column("sent_at")
    private LocalDateTime sentAt;

    public NotificationHistory() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getQueueId() { return queueId; }
    public void setQueueId(UUID queueId) { this.queueId = queueId; }
    public UUID getDestinatarioId() { return destinatarioId; }
    public void setDestinatarioId(UUID destinatarioId) { this.destinatarioId = destinatarioId; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getCanal() { return canal; }
    public void setCanal(String canal) { this.canal = canal; }
    public String getPlantillaId() { return plantillaId; }
    public void setPlantillaId(String plantillaId) { this.plantillaId = plantillaId; }
    public String getVariables() { return variables; }
    public void setVariables(String variables) { this.variables = variables; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getChannelStatus() { return channelStatus; }
    public void setChannelStatus(String channelStatus) { this.channelStatus = channelStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
