package com.vg.comms.domain.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("notification_queue")
public class NotificationQueue {

    @Id
    private UUID id;

    @Column("destinatario_id")
    private UUID destinatarioId;

    @Column("canal")
    private String canal;

    @Column("plantilla_id")
    private String plantillaId;

    @Column("variables")
    private String variables;

    @Column("prioridad")
    private String prioridad;

    @Column("status")
    private String status;

    @Column("retry_count")
    private Integer retryCount;

    @Column("max_retries")
    private Integer maxRetries;

    @Column("last_error")
    private String lastError;

    @Column("created_at")
    private LocalDateTime createdAt;

    @Column("updated_at")
    private LocalDateTime updatedAt;

    public NotificationQueue() {}

    public NotificationQueue(UUID destinatarioId, String canal, String plantillaId,
                              String variables, String prioridad) {
        this.id = UUID.randomUUID();
        this.destinatarioId = destinatarioId;
        this.canal = canal;
        this.plantillaId = plantillaId;
        this.variables = variables;
        this.prioridad = prioridad;
        this.status = "PENDING";
        this.retryCount = 0;
        this.maxRetries = 3;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getDestinatarioId() { return destinatarioId; }
    public void setDestinatarioId(UUID destinatarioId) { this.destinatarioId = destinatarioId; }
    public String getCanal() { return canal; }
    public void setCanal(String canal) { this.canal = canal; }
    public String getPlantillaId() { return plantillaId; }
    public void setPlantillaId(String plantillaId) { this.plantillaId = plantillaId; }
    public String getVariables() { return variables; }
    public void setVariables(String variables) { this.variables = variables; }
    public String getPrioridad() { return prioridad; }
    public void setPrioridad(String prioridad) { this.prioridad = prioridad; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public Integer getMaxRetries() { return maxRetries; }
    public void setMaxRetries(Integer maxRetries) { this.maxRetries = maxRetries; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
