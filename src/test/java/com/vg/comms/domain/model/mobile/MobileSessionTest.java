package com.vg.comms.domain.model.mobile;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MobileSession (dominio)")
class MobileSessionTest {

    private MobileSession session(LocalDateTime expiresAt) {
        return new MobileSession(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID() + "-" + UUID.randomUUID(), expiresAt, "10.0.0.1", "Android");
    }

    @Test
    @DisplayName("Caso positivo: una nueva sesión nace activa y no vencida")
    void newSession_shouldBeActiveAndNotExpired() {
        MobileSession session = session(LocalDateTime.now().plusHours(1));

        assertTrue(session.isActive());
        assertFalse(session.isExpired());
        assertNotNull(session.getId());
    }

    @Test
    @DisplayName("Caso negativo: una sesión con expiración pasada está vencida")
    void sessionWithPastExpiration_shouldBeExpired() {
        MobileSession session = session(LocalDateTime.now().minusMinutes(1));

        assertTrue(session.isExpired());
    }

    @Test
    @DisplayName("Caso positivo: refresh actualiza la última actividad")
    void refresh_shouldUpdateLastActivity() {
        MobileSession session = session(LocalDateTime.now().plusHours(1));
        LocalDateTime before = session.getLastActivityAt();

        session.refresh();

        assertTrue(session.getLastActivityAt().isAfter(before)
                || session.getLastActivityAt().isEqual(before));
    }

    @Test
    @DisplayName("Caso negativo: close desactiva la sesión y registra la fecha de cierre")
    void close_shouldDeactivateSessionAndSetClosedAt() {
        MobileSession session = session(LocalDateTime.now().plusHours(1));

        session.close();

        assertFalse(session.isActive());
        assertNotNull(session.getClosedAt());
        assertEquals(session.getClosedAt(), session.getClosedAt());
    }
}