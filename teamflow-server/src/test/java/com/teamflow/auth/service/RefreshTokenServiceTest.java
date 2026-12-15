package com.teamflow.auth.service;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.config.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/** 刷新令牌测试：过期、重放、并发消费与同族轮换。 */
class RefreshTokenServiceTest {

    private static final JwtProperties PROPERTIES = new JwtProperties(
            "teamflow", "0123456789012345678901234567890123456789", Duration.ofMinutes(15), Duration.ofDays(7));

    @Mock
    private RefreshSessionMapper sessionMapper;

    @Mock
    private SessionRevocationService sessionRevocationService;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(sessionMapper, PROPERTIES, sessionRevocationService);
    }

    @Test
    void rejectsUnknownToken() {
        when(sessionMapper.findByTokenHash(any())).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));
        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
    }

    @Test
    void detectsReplayAndRevokesWholeFamily() {
        UUID family = UUID.randomUUID();
        when(sessionMapper.findByTokenHash(any()))
                .thenReturn(Optional.of(session(1L, family, Instant.now().plusSeconds(60), Instant.now())));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
        verify(sessionRevocationService).revokeFamily(family);
        verify(sessionMapper, never()).consume(anyLong());
    }

    @Test
    void rejectsExpiredToken() {
        when(sessionMapper.findByTokenHash(any()))
                .thenReturn(Optional.of(session(1L, UUID.randomUUID(), Instant.now().minusSeconds(1), null)));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
        verify(sessionMapper, never()).consume(anyLong());
    }

    @Test
    void revokesFamilyWhenConcurrentRefreshLosesRace() {
        UUID family = UUID.randomUUID();
        when(sessionMapper.findByTokenHash(any()))
                .thenReturn(Optional.of(session(7L, family, Instant.now().plusSeconds(60), null)));
        when(sessionMapper.consume(7L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
        verify(sessionRevocationService).revokeFamily(family);
    }

    @Test
    void rotationIssuesNewTokenInSameFamily() {
        UUID family = UUID.randomUUID();
        when(sessionMapper.findByTokenHash(any()))
                .thenReturn(Optional.of(session(7L, family, Instant.now().plusSeconds(60), null)));
        when(sessionMapper.consume(7L)).thenReturn(1);
        when(sessionMapper.insert(any())).thenReturn(1);

        RefreshTokenService.RotatedSession rotated = service.rotate("old-token", "ua", "127.0.0.1");

        assertEquals(7L, rotated.userId());
        assertEquals(family, rotated.tokenFamily());
        assertNotEquals("old-token", rotated.rawToken());
        verify(sessionMapper).insert(org.mockito.ArgumentMatchers.argThat(session ->
                family.equals(session.getTokenFamily()) && session.getTokenHash() != null));
    }

    @Test
    void concurrentLoserDoesNotRevokeRecentlyRotatedFamily() {
        UUID family = UUID.randomUUID();
        RefreshSessionEntity active = session(7L, family, Instant.now().plusSeconds(60), null);
        RefreshSessionEntity recentlyConsumed = session(7L, family, Instant.now().plusSeconds(60), Instant.now());
        recentlyConsumed.setLastUsedAt(Instant.now());
        when(sessionMapper.findByTokenHash(any()))
                .thenReturn(Optional.of(active), Optional.of(recentlyConsumed));
        when(sessionMapper.hasActiveInFamily(org.mockito.ArgumentMatchers.eq(family), any())).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
        verify(sessionRevocationService, never()).revokeFamily(family);
        verify(sessionMapper, never()).consume(anyLong());
    }

    @Test
    void oldReplayOutsideGraceWindowStillRevokesFamily() {
        UUID family = UUID.randomUUID();
        RefreshSessionEntity expiredUse = session(7L, family, Instant.now().plusSeconds(60), Instant.now().minusSeconds(60));
        expiredUse.setLastUsedAt(Instant.now().minusSeconds(60));
        when(sessionMapper.findByTokenHash(any())).thenReturn(Optional.of(expiredUse));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.rotate("raw", "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
        verify(sessionRevocationService).revokeFamily(family);
    }

    private static RefreshSessionEntity session(Long id, UUID family, Instant expiresAt, Instant revokedAt) {
        RefreshSessionEntity entity = new RefreshSessionEntity();
        entity.setId(id);
        entity.setUserId(7L);
        entity.setTokenFamily(family);
        entity.setExpiresAt(expiresAt);
        entity.setRevokedAt(revokedAt);
        return entity;
    }
}
