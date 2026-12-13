package com.teamflow.task.dto;

import com.teamflow.task.entity.TaskEntity;

import java.time.Instant;
import java.time.LocalDate;

/** 任务对外视图，包含看板排序与乐观锁版本。 */
public record TaskDto(Long id, Long workspaceId, Long projectId, String title, String description,
                      String status, String priority, Long assigneeId, LocalDate dueDate,
                      Long position, Long version, Long createdBy, Instant createdAt, Instant updatedAt) {

    public static TaskDto from(TaskEntity task) {
        return new TaskDto(task.getId(), task.getWorkspaceId(), task.getProjectId(), task.getTitle(),
                task.getDescription(), task.getStatus(), task.getPriority(), task.getAssigneeId(),
                task.getDueDate(), task.getPosition(), task.getVersion(), task.getCreatedBy(),
                task.getCreatedAt(), task.getUpdatedAt());
    }
}
