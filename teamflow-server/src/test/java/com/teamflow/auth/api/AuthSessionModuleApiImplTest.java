package com.teamflow.auth.api;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthSessionModuleApiImplTest {

    @Mock
    private RefreshSessionMapper mapper;

    @Test
    void delegatesSessionReadsAndRevocation() {
        AuthSessionModuleApi api = new AuthSessionModuleApiImpl(mapper);
        UUID family = UUID.randomUUID();
        Instant now = Instant.now();
        RefreshSessionEntity session = new RefreshSessionEntity();
        session.setId(9L);
        when(mapper.findActiveByUser(7L, now)).thenReturn(List.of(session));
        when(mapper.findActiveByIdAndUser(9L, 7L, now)).thenReturn(Optional.of(session));
        when(mapper.isAccessSessionActive(7L, family, now)).thenReturn(true);
        when(mapper.lockFamily(family)).thenReturn(true);
        when(mapper.revokeFamily(family)).thenReturn(1);

        assertEquals(List.of(session), api.findActiveByUser(7L, now));
        assertTrue(api.findActiveByIdAndUser(9L, 7L, now).isPresent());
        assertTrue(api.isAccessSessionActive(7L, family, now));
        assertTrue(api.lockFamily(family));
        assertEquals(1, api.revokeFamily(family));

        verify(mapper).findActiveByUser(7L, now);
        verify(mapper).findActiveByIdAndUser(9L, 7L, now);
        verify(mapper).isAccessSessionActive(7L, family, now);
        verify(mapper).lockFamily(family);
        verify(mapper).revokeFamily(family);
    }
}
