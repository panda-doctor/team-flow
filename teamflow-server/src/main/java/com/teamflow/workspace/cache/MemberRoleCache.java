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
import java.util.concurrent.atomic.AtomicLong;

/**
 * 角色缓存组件（非授权事实来源）：授权路径已全部回源数据库，本缓存仅保留用于运维/兼容观察；
 * Key 仍强制包含 workspaceId，Redis 不可用时不影响任何权限判断。
 */
@Component
public class MemberRoleCache {

    private static final Logger log = LoggerFactory.getLogger(MemberRoleCache.class);
    private static final String PREFIX = "tf:member-role:";

    private final StringRedisTemplate redis;
    private final Duration ttl;
    private final AtomicLong lastWarningAt = new AtomicLong(0);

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
            warnThrottled("Member role cache unavailable", ex);
            return Optional.empty();
        }
    }

    public void put(Long workspaceId, Long userId, String role) {
        try {
            redis.opsForValue().set(key(workspaceId, userId), role, ttl);
        } catch (RuntimeException ex) {
            warnThrottled("Member role cache write failed", ex);
        }
    }

    public void evict(Long workspaceId, Long userId) {
        try {
            redis.delete(key(workspaceId, userId));
        } catch (RuntimeException ex) {
            warnThrottled("Member role cache evict failed", ex);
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

    /** Redis 故障时每 30 秒最多告警一次，避免权限检查刷日志。 */
    private void warnThrottled(String message, RuntimeException ex) {
        long now = System.currentTimeMillis();
        long last = lastWarningAt.get();
        if (now - last > 30_000 && lastWarningAt.compareAndSet(last, now)) {
            log.warn("{}: {}", message, ex.getMessage());
        }
    }
}
