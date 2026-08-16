package com.vg.comms.domain.exception;

public class SessionExpiredException extends RuntimeException {
    public SessionExpiredException(String message) { super(message); }
}
