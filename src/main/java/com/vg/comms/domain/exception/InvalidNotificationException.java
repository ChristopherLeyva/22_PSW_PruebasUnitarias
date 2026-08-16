package com.vg.comms.domain.exception;

public class InvalidNotificationException extends RuntimeException {
    public InvalidNotificationException(String message) {
        super("Notificación inválida: " + message);
    }
}
