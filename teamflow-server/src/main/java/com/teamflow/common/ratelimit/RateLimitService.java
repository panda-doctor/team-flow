package com.teamflow.common.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis 固定窗口限流，见 docs/TECHNICAL_DESIGN.md 第 11 节。
 * INCR 与过期时间通过 Lua 原子完成；Redis 不可用时使用本机内存窗口兜底，不放行无限流量。
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);
    private static final DefaultRedisScript<List> RATE_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            local ttl = redis.call('TTL', KEYS[1])
            if count == 1 or ttl < 0 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
                ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """, List.class);

    private final StringRedisTemplate redis;
    private final LocalRateLimiter localLimiter = new LocalRateLimiter();
    private final AtomicLong lastWarningAt = new AtomicLong(0);

    public RateLimitService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * @return 空表示放行；有值表示已超限，值为建议的 Retry-After 秒数
     */
    public Optional<Long> tryConsume(String key, int limit, Duration window) {
        long windowSeconds = Math.max(1L, window.toSeconds());
        try {
            List<?> result = redis.execute(RATE_SCRIPT, List.of(key), String.valueOf(windowSeconds));
            if (result == null || result.size() < 2) {
                throw new IllegalStateException("Unexpected rate-limit script result");
            }
            long count = ((Number) result.get(0)).longValue();
            long ttl = ((Number) result.get(1)).longValue();
            if (count > limit) {
                return Optional.of(ttl > 0 ? ttl : windowSeconds);
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            warnThrottled("Rate limit unavailable, using local fallback", ex);
            return localLimiter.tryConsume(key, limit, window);
        }
    }

    private void warnThrottled(String message, RuntimeException ex) {
        long now = System.currentTimeMillis();
        long last = lastWarningAt.get();
        if (now - last > 30_000 && lastWarningAt.compareAndSet(last, now)) {
            log.warn("{}: {}", message, ex.getMessage());
        }
    }
}
