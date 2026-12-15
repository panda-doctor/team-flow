package com.teamflow.auth.api;

import com.teamflow.auth.entity.RefreshSessionEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 认证模块跨模块会话 API。其他模块只能通过本接口查询或撤销令牌族，不得直接访问 RefreshSessionMapper。
 */
public interface AuthSessionModuleApi {

    boolean isAccessSessionActive(Long userId, UUID tokenFamily, Instant now);

    List<RefreshSessionEntity> findActiveByUser(Long userId, Instant now);

    Optional<RefreshSessionEntity> findActiveByIdAndUser(Long id, Long userId, Instant now);

    boolean lockFamily(UUID tokenFamily);

    int revokeFamily(UUID tokenFamily);
}
