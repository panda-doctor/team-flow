package com.teamflow.workspace.dto;

import com.teamflow.workspace.entity.WorkspaceEntity;

import java.time.Instant;

/** 工作区视图：附带当前用户在该工作区的角色，前端据此控制按钮显隐（后端仍会校验）。 */
public record WorkspaceDto(Long id, String name, String description, Long ownerId, String role, Instant createdAt) {

    public static WorkspaceDto of(WorkspaceEntity workspace, String role) {
        return new WorkspaceDto(workspace.getId(), workspace.getName(), workspace.getDescription(),
                workspace.getOwnerId(), role, workspace.getCreatedAt());
    }
}
