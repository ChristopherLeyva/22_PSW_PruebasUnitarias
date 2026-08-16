package com.vg.comms.application.port.in.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public class SendGroupedRequest {

    @NotEmpty(message = "Se requiere al menos un destinatario")
    @Size(max = 100, message = "No se pueden enviar más de 100 notificaciones agrupadas")
    private List<@Valid SendRequest> notifications;

    public List<SendRequest> getNotifications() { return notifications; }
    public void setNotifications(List<SendRequest> notifications) { this.notifications = notifications; }
}
