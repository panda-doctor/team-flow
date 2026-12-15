package com.teamflow.user.service;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.auth.service.SessionRevocationService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.user.dto.UpdateProfileRequest;
import com.teamflow.user.entity.UserEntity;
import com.teamflow.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private RefreshSessionMapper sessionMapper;
    @Mock
    private SessionRevocationService sessionRevocationService;

    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(userMapper, sessionMapper, sessionRevocationService);
    }

    @Test
    void profileAndUpdateDisplayName() {
        UserEntity user = user();
        when(userMapper.findById(1L)).thenReturn(Optional.of(user));
        when(userMapper.updateDisplayName(eq(1L), eq("Alice New"), any(Instant.class))).thenAnswer(invocation -> {
            user.setDisplayName(invocation.getArgument(1));
            return 1;
        });

        assertEquals("Alice", service.profile(1L).displayName());
        assertEquals("Alice New", service.updateProfile(1L, new UpdateProfileRequest("Alice New")).displayName());
        verify(userMapper).updateDisplayName(eq(1L), eq("Alice New"), any(Instant.class));
    }

    @Test
    void activeSessionsMapRefreshedFamilies() {
        RefreshSessionEntity session = session();
        when(sessionMapper.findActiveByUser(eq(1L), any(Instant.class))).thenReturn(List.of(session));

        var sessions = service.activeSessions(1L);

        assertEquals(1, sessions.size());
        assertEquals(9L, sessions.get(0).id());
    }

    @Test
    void revokeSessionLocksAndRevokesWholeFamily() {
        RefreshSessionEntity session = session();
        when(sessionMapper.findActiveByIdAndUser(eq(9L), eq(1L), any(Instant.class)))
                .thenReturn(Optional.of(session));

        service.revokeSession(1L, 9L);

        verify(sessionMapper).lockFamily(session.getTokenFamily());
        verify(sessionMapper).revokeFamily(session.getTokenFamily());
        verify(sessionRevocationService).closeFamilyAfterCommit(session.getTokenFamily());
    }

    @Test
    void revokeMissingSessionReturns404() {
        when(sessionMapper.findActiveByIdAndUser(eq(9L), eq(1L), any(Instant.class)))
                .thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.revokeSession(1L, 9L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
    }

    private static UserEntity user() {
        UserEntity entity = new UserEntity();
        entity.setId(1L);
        entity.setEmail("alice@example.com");
        entity.setDisplayName("Alice");
        return entity;
    }

    private static RefreshSessionEntity session() {
        RefreshSessionEntity entity = new RefreshSessionEntity();
        entity.setId(9L);
        entity.setUserId(1L);
        entity.setTokenHash("hash");
        entity.setTokenFamily(UUID.randomUUID());
        entity.setExpiresAt(Instant.now().plusSeconds(60));
        return entity;
    }
}
