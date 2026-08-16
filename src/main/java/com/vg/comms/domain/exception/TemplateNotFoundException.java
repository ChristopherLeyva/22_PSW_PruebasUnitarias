package com.vg.comms.domain.exception;

public class TemplateNotFoundException extends RuntimeException {
    public TemplateNotFoundException(String id) {
        super("Plantilla no encontrada: " + id);
    }
}
