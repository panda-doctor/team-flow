package com.teamflow.domain.enums;

/** 邀请状态；EXPIRED 由 expires_at 判定，表中不重复存储。 */
public enum InvitationStatus {
    PENDING,
    ACCEPTED,
    REVOKED,
    EXPIRED
}
