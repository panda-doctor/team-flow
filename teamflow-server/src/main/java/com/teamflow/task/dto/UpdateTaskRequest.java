package com.teamflow.task.dto;

import com.teamflow.domain.enums.TaskPriority;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** 更新任务字段；version 用于乐观锁，状态变更走 move 接口。 */
public record UpdateTaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotNull TaskPriority priority,
        Long assigneeId,
        LocalDate dueDate,
        @NotNull @Min(0) Long version) {
}
