package com.teamflow.common.ratelimit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock
    private StringRedisTemplate redis;

    @Test
    void usesScriptCountAndTtlForRetryAfter() {
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(List.of(3L, 42L));
        RateLimitService service = new RateLimitService(redis);

        assertEquals(java.util.Optional.of(42L), service.tryConsume("key", 2, Duration.ofMinutes(1)));
    }

    @Test
    void fallsBackToLocalWindowWhenRedisIsUnavailable() {
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new IllegalStateException("redis down"));
        RateLimitService service = new RateLimitService(redis);
        Duration window = Duration.ofMinutes(1);

        assertTrue(service.tryConsume("key", 1, window).isEmpty());
        assertTrue(service.tryConsume("key", 1, window).isPresent());
        verify(redis, org.mockito.Mockito.times(2)).execute(any(RedisScript.class), anyList(), any());
    }
}
