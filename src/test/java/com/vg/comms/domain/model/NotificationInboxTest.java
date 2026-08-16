package com.vg.comms.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pruebas unitarias (Caso POSITIVO y EXCEPCIÓN implícita) del modelo de dominio
 * NotificationInbox, validando el comportamiento de marcarLeida().
 */
@DisplayName("NotificationInbox (dominio)")
class NotificationInboxTest {

    @Test
    @DisplayName("Caso positivo: marcarLeida marca isRead=true y establece readAt")
    void marcarLeida_shouldSetReadFlagAndTimestamp() {
        NotificationInbox inbox = new NotificationInbox();
        inbox.setId(UUID.randomUUID());
        inbox.setRecipientUserId(UUID.randomUUID());
        inbox.setIsRead(false);
        assertNull(inbox.getReadAt());

        inbox.marcarLeida();

        assertEquals(true, inbox.getIsRead());
        assertNotNull(inbox.getReadAt());
    }

    @Test
    @DisplayName("Caso negativo: el estado inicial de una notificacion es no leida y sin fecha de lectura")
    void newNotification_shouldBeUnread() {
        NotificationInbox inbox = new NotificationInbox();
        inbox.setIsRead(false);

        assertFalse(inbox.getIsRead());
        assertNull(inbox.getReadAt());
    }
}