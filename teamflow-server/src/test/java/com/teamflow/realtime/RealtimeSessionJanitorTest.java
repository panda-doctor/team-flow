package com.teamflow.realtime;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RealtimeSessionJanitorTest {

    @Mock
    private RealtimeSessionRegistry registry;
    @Mock
    private RefreshSessionMapper sessionMapper;

    @Test
    void closesSocketWhenSessionFamilyOrUserStatusIsInvalid() {
        UUID family = UUID.randomUUID();
        when(registry.closeExpired(any(Instant.class))).thenReturn(0);
        when(registry.activeTokenFamilies())
                .thenReturn(Set.of(new RealtimeSessionRegistry.TokenFamilyRef(7L, family)));
        when(sessionMapper.isAccessSessionActive(eq(7L), eq(family), any(Instant.class))).thenReturn(false);
        when(registry.closeTokenFamily(family)).thenReturn(1);

        new RealtimeSessionJanitor(registry, sessionMapper).closeExpiredSessions();

        verify(registry).closeTokenFamily(family);
    }
}
