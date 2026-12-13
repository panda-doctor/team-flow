package com.teamflow.invitation.dto;

import com.teamflow.invitation.entity.InvitationEntity;

import java.time.Instant;

/** 邀请列表项；status 由接受/撤销时间与有效期推导。 */
public record InvitationDto(Long id, String email, String role, String status, Instant expiresAt, Instant createdAt) {

    public static InvitationDto from(InvitationEntity entity, Instant now) {
        return new InvitationDto(entity.getId(), entity.getEmail(), entity.getRole(),
                statusOf(entity, now), entity.getExpiresAt(), entity.getCreatedAt());
    }

    public static String statusOf(InvitationEntity entity, Instant now) {
        if (entity.getAcceptedAt() != null) {
            return "ACCEPTED";
        }
        if (entity.getRevokedAt() != null) {
            return "REVOKED";
        }
        if (entity.getExpiresAt().isBefore(now)) {
            return "EXPIRED";
        }
        return "PENDING";
    }
}
