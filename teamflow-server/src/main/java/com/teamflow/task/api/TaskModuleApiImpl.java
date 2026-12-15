package com.teamflow.task.api;

import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class TaskModuleApiImpl implements TaskModuleApi {

    private final TaskMapper mapper;

    public TaskModuleApiImpl(TaskMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<TaskEntity> findActive(Long workspaceId, Long id) {
        return mapper.findActive(workspaceId, id);
    }

    @Override
    public List<TaskEntity> clearAssignee(Long workspaceId, Long assigneeId) {
        return mapper.clearAssignee(workspaceId, assigneeId);
    }
}
