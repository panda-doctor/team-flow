package com.teamflow.domain.enums;

/** 通知类型；取值必须与 notifications.type 的 CHECK 约束保持一致。 */
public enum NotificationType {
    TASK_ASSIGNED,
    TASK_STATUS_CHANGED,
    COMMENT_ADDED,
    INVITATION_ACCEPTED,
    MEMBER_ROLE_CHANGED
}
