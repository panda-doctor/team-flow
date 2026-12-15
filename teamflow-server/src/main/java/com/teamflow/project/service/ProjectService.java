package com.teamflow.project.service;

import com.teamflow.common.api.PageResponse;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.paging.SortWhitelist;
import com.teamflow.domain.enums.ProjectStatus;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.project.dto.CreateProjectRequest;
import com.teamflow.project.dto.ProjectDto;
import com.teamflow.project.dto.UpdateProjectRequest;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Map;

/**
 * 项目模块入口：项目分页、创建、修改、归档与删除。
 * 创建/修改/删除需要 MANAGER 及以上（ADR-015），删除会级联软删除其下任务。
 */
@Service
public class ProjectService {

    private static final Map<String, String> SORTABLE = Map.of(
            "createdAt", "created_at",
            "updatedAt", "updated_at",
            "name", "name",
            "status", "status");

    private final ProjectMapper projectMapper;
    private final WorkspaceAccess access;
    private final AuditService auditService;

    public ProjectService(ProjectMapper projectMapper, WorkspaceAccess access, AuditService auditService) {
        this.projectMapper = projectMapper;
        this.access = access;
        this.auditService = auditService;
    }

    public PageResponse<ProjectDto> list(Long workspaceId, Long userId, PageQuery page, ProjectStatus status) {
        access.requireMember(workspaceId, userId);
        String orderBy = SortWhitelist.resolve(page.sort(), SORTABLE, "created_at DESC", "id");
        String statusValue = status == null ? null : status.name();
        long total = projectMapper.count(workspaceId, statusValue);
        List<ProjectDto> items = projectMapper.findPage(workspaceId, statusValue, orderBy,
                        page.size(), page.offset()).stream()
                .map(ProjectDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    public ProjectDto get(Long workspaceId, Long projectId, Long userId) {
        access.requireMember(workspaceId, userId);
        return ProjectDto.from(requireProject(workspaceId, projectId));
    }

    @Transactional
    public ProjectDto create(Long workspaceId, Long userId, CreateProjectRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MANAGER);
        ProjectEntity project = new ProjectEntity();
        project.setWorkspaceId(workspaceId);
        project.setName(request.name().trim());
        project.setDescription(request.description());
        project.setStatus((request.status() == null ? ProjectStatus.ACTIVE : request.status()).name());
        project.setOwnerId(userId);
        project.setCreatedBy(userId);
        projectMapper.insert(project);
        auditService.record(workspaceId, userId, "PROJECT_CREATED", "PROJECT", project.getId(),
                Map.of("name", project.getName()));
        return ProjectDto.from(requireProject(workspaceId, project.getId()));
    }

    @Transactional
    public ProjectDto update(Long workspaceId, Long projectId, Long userId, UpdateProjectRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MANAGER);
        requireProjectForUpdate(workspaceId, projectId);
        projectMapper.update(workspaceId, projectId, request.name().trim(),
                request.description(), request.status().name());
        auditService.record(workspaceId, userId, "PROJECT_UPDATED", "PROJECT", projectId,
                Map.of("name", request.name().trim(), "status", request.status().name()));
        return ProjectDto.from(requireProject(workspaceId, projectId));
    }

    @Transactional
    public void delete(Long workspaceId, Long projectId, Long userId) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MANAGER);
        requireProjectForUpdate(workspaceId, projectId);
        projectMapper.softDeleteTasks(workspaceId, projectId);
        if (projectMapper.softDelete(workspaceId, projectId) == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在或已删除");
        }
        auditService.record(workspaceId, userId, "PROJECT_DELETED", "PROJECT", projectId, Map.of());
    }

    private ProjectEntity requireProject(Long workspaceId, Long projectId) {
        return projectMapper.findActive(workspaceId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
    }

    private ProjectEntity requireProjectForUpdate(Long workspaceId, Long projectId) {
        return projectMapper.findActiveForUpdate(workspaceId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
    }
}
