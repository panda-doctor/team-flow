package com.teamflow.common.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Redis 固定窗口限流，见 docs/TECHNICAL_DESIGN.md 第 11 节。
 * Redis 不可用时按"放行"处理并记录告警：限流是保护措施，不应导致认证整体不可用。
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final StringRedisTemplate redis;

    public RateLimitService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * @return 空表示放行；有值表示已超限，值为建议的 Retry-After 秒数
     */
    public Optional<Long> tryConsume(String key, int limit, Duration window) {
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, window);
            }
            if (count != null && count > limit) {
                Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
                return Optional.of(ttl == null || ttl < 0 ? window.toSeconds() : ttl);
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("Rate limit unavailable, allowing request: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
