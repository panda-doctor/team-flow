package com.teamflow.common.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalRateLimiterTest {

    @Test
    void blocksAfterLimitAndRecoversAfterWindow() throws Exception {
        LocalRateLimiter limiter = new LocalRateLimiter();
        Duration window = Duration.ofMillis(80);

        assertTrue(limiter.tryConsume("key", 2, window).isEmpty());
        assertTrue(limiter.tryConsume("key", 2, window).isEmpty());
        assertTrue(limiter.tryConsume("key", 2, window).isPresent());
        assertTrue(limiter.tryConsume("other", 2, window).isEmpty());

        Thread.sleep(120);
        assertTrue(limiter.tryConsume("key", 2, window).isEmpty());
    }
}
