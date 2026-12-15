package com.teamflow.common.ratelimit;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Redis 故障时的单机固定窗口兜底；仅保护当前实例，不追求跨实例精确一致。 */
class LocalRateLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;
    private static final long CLEANUP_AGE_NANOS = Duration.ofHours(1).toNanos();

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    Optional<Long> tryConsume(String key, int limit, Duration window) {
        long windowNanos = Math.max(1_000_000L, window.toNanos());
        long now = System.nanoTime();
        cleanupIfNeeded(now);
        Window state = windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.startedAtNanos() >= windowNanos) {
                return new Window(now, 1);
            }
            return new Window(current.startedAtNanos(), current.count() + 1);
        });
        if (state.count() > limit) {
            long remaining = windowNanos - (now - state.startedAtNanos());
            long retryAfter = Math.max(1L, (remaining + 999_999_999L) / 1_000_000_000L);
            return Optional.of(retryAfter);
        }
        return Optional.empty();
    }

    private void cleanupIfNeeded(long now) {
        if (windows.size() < CLEANUP_THRESHOLD) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().startedAtNanos() > CLEANUP_AGE_NANOS);
    }

    private record Window(long startedAtNanos, int count) {
    }
}
