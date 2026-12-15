package com.teamflow.realtime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RealtimeSessionRegistryTest {

    private final WebSocketSession session = mock(WebSocketSession.class);
    private RealtimeSessionRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new RealtimeSessionRegistry();
        when(session.getId()).thenReturn("s1");
        when(session.isOpen()).thenReturn(true);
    }

    @Test
    void closesSessionsOfRemovedMember() throws Exception {
        registry.register(session);
        registry.bindUser("s1", 7L, Instant.now().plusSeconds(600));

        assertEquals(1, registry.closeUserSessions(7L));
        verify(session).close(any(CloseStatus.class));
        assertEquals(0, registry.closeUserSessions(7L));
    }

    @Test
    void closesExpiredSessionsOnly() {
        registry.register(session);
        registry.bindUser("s1", 7L, Instant.now().minusSeconds(1));

        assertEquals(1, registry.closeExpired(Instant.now()));
    }

    @Test
    void keepsSessionsBeforeExpiry() {
        registry.register(session);
        registry.bindUser("s1", 7L, Instant.now().plusSeconds(600));

        assertEquals(0, registry.closeExpired(Instant.now()));
    }

    @Test
    void unregisterRemovesSessionFromIndex() {
        registry.register(session);
        registry.bindUser("s1", 7L, Instant.now().plusSeconds(600));
        registry.unregister("s1");

        assertEquals(0, registry.closeUserSessions(7L));
    }

    @Test
    void closesSessionsOfRevokedTokenFamily() throws Exception {
        UUID family = UUID.randomUUID();
        registry.register(session);
        registry.bindUser("s1", 7L, family, Instant.now().plusSeconds(600));

        assertEquals(1, registry.closeTokenFamily(family));
        verify(session).close(any(CloseStatus.class));
        assertEquals(0, registry.closeTokenFamily(family));
    }
}
