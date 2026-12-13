package com.teamflow.task.dto;

import com.teamflow.domain.enums.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** 创建任务；状态固定为 TODO，position 由服务端计算。 */
public record CreateTaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        TaskPriority priority,
        Long assigneeId,
        LocalDate dueDate) {
}
