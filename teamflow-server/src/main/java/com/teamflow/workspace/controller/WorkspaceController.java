package com.teamflow.workspace.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.workspace.dto.CreateWorkspaceRequest;
import com.teamflow.workspace.dto.TransferOwnershipRequest;
import com.teamflow.workspace.dto.UpdateWorkspaceRequest;
import com.teamflow.workspace.dto.WorkspaceDto;
import com.teamflow.workspace.service.WorkspaceService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 工作区接口，契约见 docs/API.md 第 3 节。 */
@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    /**
     * 创建工作区，创建者自动成为 OWNER
     * @param jwt
     * @param request
     * @return
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<WorkspaceDto> create(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody CreateWorkspaceRequest request) {
        return ApiResponse.success(workspaceService.create(CurrentUser.id(jwt), request));
    }

    /**
     * 查询当前用户所属的工作区列表
     * @param jwt
     * @return
     */
    @GetMapping
    public ApiResponse<List<WorkspaceDto>> list(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(workspaceService.list(CurrentUser.id(jwt)));
    }

    /**
     * 查询指定工作区详情
     * @param jwt
     * @param workspaceId
     * @return
     */
    @GetMapping("/{workspaceId}")
    public ApiResponse<WorkspaceDto> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId) {
        return ApiResponse.success(workspaceService.get(workspaceId, CurrentUser.id(jwt)));
    }

    /**
     * 修改工作区基础信息
     * @param jwt
     * @param workspaceId
     * @param request
     * @return
     */
    @PutMapping("/{workspaceId}")
    public ApiResponse<WorkspaceDto> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                            @Valid @RequestBody UpdateWorkspaceRequest request) {
        return ApiResponse.success(workspaceService.update(workspaceId, CurrentUser.id(jwt), request));
    }

    /**
     * 删除工作区并级联软删除其下资源
     * @param jwt
     * @param workspaceId
     * @return
     */
    @DeleteMapping("/{workspaceId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId) {
        workspaceService.delete(workspaceId, CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }

    /**
     * 转让工作区所有权
     * @param jwt
     * @param workspaceId
     * @param request
     * @return
     */
    @PostMapping("/{workspaceId}/transfer-ownership")
    public ApiResponse<WorkspaceDto> transferOwnership(@AuthenticationPrincipal Jwt jwt,
                                                       @PathVariable Long workspaceId,
                                                       @Valid @RequestBody TransferOwnershipRequest request) {
        return ApiResponse.success(workspaceService.transferOwnership(workspaceId, CurrentUser.id(jwt), request));
    }
}
