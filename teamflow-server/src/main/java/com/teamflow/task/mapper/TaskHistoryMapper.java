package com.teamflow.task.mapper;

import com.teamflow.task.entity.TaskHistoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** task_history 表访问：状态变更与查询，历史不随任务软删除清理。 */
@Mapper
public interface TaskHistoryMapper {

    int insert(TaskHistoryEntity history);

    List<TaskHistoryEntity> findByTask(@Param("workspaceId") Long workspaceId, @Param("taskId") Long taskId);
}
