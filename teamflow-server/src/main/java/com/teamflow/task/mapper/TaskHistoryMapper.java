package com.teamflow.task.mapper;

import com.teamflow.task.entity.TaskHistoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface TaskHistoryMapper {

    int insert(TaskHistoryEntity history);

    List<TaskHistoryEntity> findByTask(@Param("workspaceId") Long workspaceId, @Param("taskId") Long taskId);
}
