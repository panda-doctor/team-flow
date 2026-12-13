package com.teamflow.user.dto;

import com.teamflow.auth.entity.RefreshSessionEntity;

import java.time.Instant;

/** 登录会话列表项，用于“设备管理”场景；不暴露令牌哈希。 */
public record SessionDto(Long id, String userAgent, String ipAddress, Instant createdAt, Instant lastUsedAt) {

    public static SessionDto from(RefreshSessionEntity session) {
        return new SessionDto(session.getId(), session.getUserAgent(), session.getIpAddress(),
                session.getCreatedAt(), session.getLastUsedAt());
    }
}
