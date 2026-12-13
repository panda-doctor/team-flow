package com.teamflow.domain.enums;

/** 任务状态；允许的转换关系见 TaskStateMachine 与 docs/TECHNICAL_DESIGN.md 7.1。 */
public enum TaskStatus {
    TODO,
    IN_PROGRESS,
    BLOCKED,
    DONE,
    CANCELLED
}
