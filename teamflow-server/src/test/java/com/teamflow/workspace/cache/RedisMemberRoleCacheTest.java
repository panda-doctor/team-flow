package com.teamflow.workspace.cache;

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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 真实 Redis 上的缓存命中、失效与 TTL 过期验证；本地无 Docker 时自动跳过。 */
@Testcontainers(disabledWithoutDocker = true)
class RedisMemberRoleCacheTest {

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private static MemberRoleCache cache;

    @BeforeAll
    static void setUp() {
        RedisStandaloneConfiguration config =
                new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
        factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        redis.afterPropertiesSet();
        cache = new MemberRoleCache(redis, Duration.ofSeconds(2));
    }

    @AfterAll
    static void tearDown() {
        if (factory != null) {
            factory.destroy();
        }
    }

    @Test
    void putGetAndEvict() {
        cache.put(1L, 2L, "MEMBER");
        assertEquals(Optional.of("MEMBER"), cache.role(1L, 2L));

        cache.evict(1L, 2L);
        assertTrue(cache.role(1L, 2L).isEmpty());
    }

    @Test
    void keyIsWorkspaceScopedAndExpires() throws Exception {
        cache.put(1L, 2L, "MEMBER");
        assertTrue(cache.role(2L, 2L).isEmpty(), "不同工作区的 Key 必须隔离");

        Thread.sleep(2_500);
        assertTrue(cache.role(1L, 2L).isEmpty(), "TTL 到期后缓存必须失效");
    }
}
