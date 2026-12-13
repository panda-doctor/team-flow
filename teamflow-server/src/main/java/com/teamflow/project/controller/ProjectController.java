package com.teamflow.project.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.domain.enums.ProjectStatus;
import com.teamflow.project.dto.CreateProjectRequest;
import com.teamflow.project.dto.ProjectDto;
import com.teamflow.project.dto.UpdateProjectRequest;
import com.teamflow.project.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 项目接口，契约见 docs/API.md 第 4 节。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /**
     * 分页查询工作区项目
     * @param jwt
     * @param workspaceId
     * @param page
     * @param size
     * @param sort
     * @param status
     * @return
     */
    @GetMapping
    public ApiResponse<PageResponse<ProjectDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable Long workspaceId,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer size,
                                                      @RequestParam(required = false) String sort,
                                                      @RequestParam(required = false) ProjectStatus status) {
        return ApiResponse.success(projectService.list(workspaceId, CurrentUser.id(jwt),
                PageQuery.of(page, size, sort), status));
    }

    /**
     * 创建工作区项目
     * @param jwt
     * @param workspaceId
     * @param request
     * @return
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ProjectDto> create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                          @Valid @RequestBody CreateProjectRequest request) {
        return ApiResponse.success(projectService.create(workspaceId, CurrentUser.id(jwt), request));
    }

    /**
     * 查询项目详情
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @return
     */
    @GetMapping("/{projectId}")
    public ApiResponse<ProjectDto> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long projectId) {
        return ApiResponse.success(projectService.get(workspaceId, projectId, CurrentUser.id(jwt)));
    }

    /**
     * 修改项目信息或归档状态
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @param request
     * @return
     */
    @PutMapping("/{projectId}")
    public ApiResponse<ProjectDto> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                          @PathVariable Long projectId,
                                          @Valid @RequestBody UpdateProjectRequest request) {
        return ApiResponse.success(projectService.update(workspaceId, projectId, CurrentUser.id(jwt), request));
    }

    /**
     * 删除指定工作空间下的项目
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @return
     */
    /**
     * 删除指定工作空间下的项目
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @return
     */
    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long projectId) {
        projectService.delete(workspaceId, projectId, CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }
}
