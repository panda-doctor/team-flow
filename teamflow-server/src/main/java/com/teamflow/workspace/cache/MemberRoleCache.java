package com.teamflow.workspace.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.Optional;

/**
 * 工作区成员角色缓存：Key 强制包含 workspaceId，TTL 兜底；
 * Redis 不可用时退化为直接查库，缓存异常不影响权限判断。
 */
@Component
public class MemberRoleCache {

    private static final Logger log = LoggerFactory.getLogger(MemberRoleCache.class);
    private static final String PREFIX = "tf:member-role:";

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public MemberRoleCache(StringRedisTemplate redis,
                           @Value("${app.cache.member-ttl:60s}") Duration ttl) {
        this.redis = redis;
        this.ttl = ttl;
    }

    public Optional<String> role(Long workspaceId, Long userId) {
        try {
            String value = redis.opsForValue().get(key(workspaceId, userId));
            return Optional.ofNullable(value);
        } catch (RuntimeException ex) {
            log.warn("Member role cache unavailable: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(Long workspaceId, Long userId, String role) {
        try {
            redis.opsForValue().set(key(workspaceId, userId), role, ttl);
        } catch (RuntimeException ex) {
            log.warn("Member role cache write failed: {}", ex.getMessage());
        }
    }

    public void evict(Long workspaceId, Long userId) {
        try {
            redis.delete(key(workspaceId, userId));
        } catch (RuntimeException ex) {
            log.warn("Member role cache evict failed: {}", ex.getMessage());
        }
    }

    /**
     * 事务内失效：立即删一次降低窗口，并在提交后再次删除。
     * 若并发请求在提交前用旧数据回填缓存，afterCommit 会把它清掉，避免降级/移除延迟生效。
     */
    public void evictAfterCommit(Long workspaceId, Long userId) {
        evict(workspaceId, userId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(workspaceId, userId);
                }
            });
        }
    }

    private static String key(Long workspaceId, Long userId) {
        return PREFIX + workspaceId + ":" + userId;
    }
}
