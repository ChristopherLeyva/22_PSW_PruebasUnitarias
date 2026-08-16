package com.vg.comms.application.port.in.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public class SendRequest {

    @NotNull(message = "destinatario_id es obligatorio")
    private UUID destinatarioId;

    @NotBlank(message = "canal es obligatorio")
    @Pattern(regexp = "^(web|externo|ambos)$", message = "canal debe ser web, externo o ambos")
    private String canal;

    @NotBlank(message = "plantilla_id es obligatorio")
    @Size(max = 20, message = "plantilla_id no puede exceder 20 caracteres")
    private String plantillaId;

    @Size(max = 20, message = "número máximo de variables es 20")
    private Map<String, @Size(max = 500, message = "cada variable no puede exceder 500 caracteres") String> variables;

    @Pattern(regexp = "^(normal|urgente)$", message = "prioridad debe ser normal o urgente")
    private String prioridad;

    @Size(max = 100, message = "idempotency_key no puede exceder 100 caracteres")
    private String idempotencyKey;

    private UUID senderUserId;

    public SendRequest() {}

    public UUID getDestinatarioId() { return destinatarioId; }
    public void setDestinatarioId(UUID destinatarioId) { this.destinatarioId = destinatarioId; }
    public String getCanal() { return canal; }
    public void setCanal(String canal) { this.canal = canal; }
    public String getPlantillaId() { return plantillaId; }
    public void setPlantillaId(String plantillaId) { this.plantillaId = plantillaId; }
    public Map<String, String> getVariables() { return variables; }
    public void setVariables(Map<String, String> variables) { this.variables = variables; }
    public String getPrioridad() { return prioridad; }
    public void setPrioridad(String prioridad) { this.prioridad = prioridad; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
}
