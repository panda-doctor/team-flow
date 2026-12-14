package com.teamflow.workspace.cache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberRoleCacheTest {

    @Mock
    private StringRedisTemplate redis;

    private MemberRoleCache cache;

    @BeforeEach
    void setUp() {
        cache = new MemberRoleCache(redis, Duration.ofSeconds(60));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void evictsAgainAfterCommitToDropConcurrentRepopulation() {
        when(redis.delete(anyString())).thenReturn(true);

        cache.evictAfterCommit(1L, 2L);
        verify(redis).delete("tf:member-role:1:2");

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
        verify(redis, times(2)).delete("tf:member-role:1:2");
    }
}
