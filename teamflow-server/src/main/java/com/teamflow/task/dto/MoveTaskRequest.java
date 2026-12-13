package com.teamflow.task.dto;

import com.teamflow.domain.enums.TaskStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 移动任务：目标状态 + 目标位置 + 期望版本。 */
public record MoveTaskRequest(
        @NotNull TaskStatus targetStatus,
        @NotNull @Min(1) Long targetPosition,
        @NotNull @Min(0) Long version) {
}
