package com.teamflow.domain.enums;

/** Outbox 事件状态：PENDING 待投递，PUBLISHED 已投递，DEAD 超过重试上限。 */
public enum OutboxEventStatus {
    PENDING,
    PUBLISHED,
    DEAD
}
