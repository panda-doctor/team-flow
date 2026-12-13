package com.teamflow.user.dto;

import com.teamflow.auth.entity.RefreshSessionEntity;

import java.time.Instant;

public record SessionDto(Long id, String userAgent, String ipAddress, Instant createdAt, Instant lastUsedAt) {

    public static SessionDto from(RefreshSessionEntity session) {
        return new SessionDto(session.getId(), session.getUserAgent(), session.getIpAddress(),
                session.getCreatedAt(), session.getLastUsedAt());
    }
}
