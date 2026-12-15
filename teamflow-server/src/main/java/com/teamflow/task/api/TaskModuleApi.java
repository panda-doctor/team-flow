package com.teamflow.task.api;

import com.teamflow.task.entity.TaskEntity;

import java.util.List;
import java.util.Optional;

/**
 * 任务模块跨模块 API。其他模块只能通过本接口读取任务或执行成员移除所需的负责人清理，不得直接访问 TaskMapper。
 */
public interface TaskModuleApi {

    Optional<TaskEntity> findActive(Long workspaceId, Long id);

    List<TaskEntity> clearAssignee(Long workspaceId, Long assigneeId);
}
