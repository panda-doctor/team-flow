package com.teamflow.project.dto;

import com.teamflow.project.entity.ProjectEntity;

import java.time.Instant;

/** 项目对外视图，不包含内部创建人以外的敏感字段。 */
public record ProjectDto(Long id, Long workspaceId, String name, String description, String status,
                         Long ownerId, Long createdBy, Instant createdAt, Instant updatedAt) {

    public static ProjectDto from(ProjectEntity project) {
        return new ProjectDto(project.getId(), project.getWorkspaceId(), project.getName(),
                project.getDescription(), project.getStatus(), project.getOwnerId(),
                project.getCreatedBy(), project.getCreatedAt(), project.getUpdatedAt());
    }
}
