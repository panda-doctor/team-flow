package com.teamflow.project.api;

import com.teamflow.project.entity.ProjectEntity;

import java.util.Optional;

/**
 * 项目模块跨模块 API。其他模块只能通过本接口读取项目状态与锁语义，不得直接访问 ProjectMapper。
 */
public interface ProjectModuleApi {

    Optional<ProjectEntity> findActive(Long workspaceId, Long id);

    Optional<ProjectEntity> findActiveForShare(Long workspaceId, Long id);
}
