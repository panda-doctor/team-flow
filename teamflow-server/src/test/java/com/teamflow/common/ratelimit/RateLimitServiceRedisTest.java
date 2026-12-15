package com.teamflow.common.ratelimit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 真实 Redis 上验证原子窗口、TTL 丢失修复和并发限流。 */
@Testcontainers(disabledWithoutDocker = true)
class RateLimitServiceRedisTest {

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private static RateLimitService service;

    @BeforeAll
    static void setUp() {
        RedisStandaloneConfiguration config =
                new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
        factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        service = new RateLimitService(redis);
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) {
            factory.destroy();
        }
    }

    @Test
    void atomicWindowReturnsRemainingTtl() {
        String key = "rate:test:atomic";
        redis.delete(key);

        assertTrue(service.tryConsume(key, 2, Duration.ofMinutes(1)).isEmpty());
        assertTrue(service.tryConsume(key, 2, Duration.ofMinutes(1)).isEmpty());
        Long retryAfter = service.tryConsume(key, 2, Duration.ofMinutes(1)).orElseThrow();
        assertTrue(retryAfter > 0 && retryAfter <= 60);
        assertTrue(redis.getExpire(key) > 0);
    }

    @Test
    void repairsLostTtlInsteadOfBlockingForever() throws Exception {
        String key = "rate:test:ttl";
        redis.delete(key);
        assertEquals(true, service.tryConsume(key, 1, Duration.ofSeconds(1)).isEmpty());
        assertTrue(service.tryConsume(key, 1, Duration.ofSeconds(1)).isPresent());

        redis.persist(key);
        assertTrue(service.tryConsume(key, 1, Duration.ofSeconds(1)).isPresent());
        assertTrue(redis.getExpire(key) > 0, "TTL 丢失后必须重新设置窗口过期时间");

        Thread.sleep(1_300);
        assertFalse(service.tryConsume(key, 1, Duration.ofSeconds(1)).isPresent());
    }

    @Test
    void concurrentConsumersCannotExceedLimit() throws Exception {
        String key = "rate:test:concurrent";
        redis.delete(key);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        AtomicInteger allowed = new AtomicInteger();
        try {
            Future<?>[] futures = new Future<?>[20];
            for (int i = 0; i < futures.length; i++) {
                futures[i] = pool.submit(() -> {
                    if (service.tryConsume(key, 5, Duration.ofMinutes(1)).isEmpty()) {
                        allowed.incrementAndGet();
                    }
                });
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(5, allowed.get());
    }
}
