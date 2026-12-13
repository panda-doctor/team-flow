package com.teamflow.task.dto;

import com.teamflow.task.entity.TaskHistoryEntity;

import java.time.Instant;

/** 任务状态变更历史的对外视图。 */
public record TaskHistoryDto(Long id, Long operatorId, String oldStatus, String newStatus,
                             String remark, Instant createdAt) {

    public static TaskHistoryDto from(TaskHistoryEntity history) {
        return new TaskHistoryDto(history.getId(), history.getOperatorId(), history.getOldStatus(),
                history.getNewStatus(), history.getRemark(), history.getCreatedAt());
    }
}
