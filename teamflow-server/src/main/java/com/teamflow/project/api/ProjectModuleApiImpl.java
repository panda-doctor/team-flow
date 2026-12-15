package com.teamflow.project.api;

import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class ProjectModuleApiImpl implements ProjectModuleApi {

    private final ProjectMapper mapper;

    public ProjectModuleApiImpl(ProjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<ProjectEntity> findActive(Long workspaceId, Long id) {
        return mapper.findActive(workspaceId, id);
    }

    @Override
    public Optional<ProjectEntity> findActiveForShare(Long workspaceId, Long id) {
        return mapper.findActiveForShare(workspaceId, id);
    }
}
