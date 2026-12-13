package com.teamflow.task.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.domain.enums.TaskPriority;
import com.teamflow.domain.enums.TaskStatus;
import com.teamflow.task.dto.CreateTaskRequest;
import com.teamflow.task.dto.MoveTaskRequest;
import com.teamflow.task.dto.TaskDto;
import com.teamflow.task.dto.TaskHistoryDto;
import com.teamflow.task.dto.UpdateTaskRequest;
import com.teamflow.task.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 任务与看板接口，契约见 docs/API.md 第 5 节。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * 分页查询项目任务
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @param page
     * @param size
     * @param sort
     * @param status
     * @param priority
     * @param assigneeId
     * @return
     */
    @GetMapping("/projects/{projectId}/tasks")
    public ApiResponse<PageResponse<TaskDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable Long workspaceId,
                                                   @PathVariable Long projectId,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size,
                                                   @RequestParam(required = false) String sort,
                                                   @RequestParam(required = false) TaskStatus status,
                                                   @RequestParam(required = false) TaskPriority priority,
                                                   @RequestParam(required = false) Long assigneeId) {
        return ApiResponse.success(taskService.list(workspaceId, projectId, CurrentUser.id(jwt),
                PageQuery.of(page, size, sort), status, priority, assigneeId));
    }

    /**
     * 在项目下创建任务
     * @param jwt
     * @param workspaceId
     * @param projectId
     * @param request
     * @return
     */
    @PostMapping("/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskDto> create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long projectId,
                                       @Valid @RequestBody CreateTaskRequest request) {
        return ApiResponse.success(taskService.create(workspaceId, projectId, CurrentUser.id(jwt), request));
    }

    /**
     * 查询任务详情
     * @param jwt
     * @param workspaceId
     * @param taskId
     * @return
     */
    @GetMapping("/tasks/{taskId}")
    public ApiResponse<TaskDto> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                    @PathVariable Long taskId) {
        return ApiResponse.success(taskService.get(workspaceId, taskId, CurrentUser.id(jwt)));
    }

    /**
     * 修改任务字段（乐观锁）
     * @param jwt
     * @param workspaceId
     * @param taskId
     * @param request
     * @return
     */
    @PutMapping("/tasks/{taskId}")
    public ApiResponse<TaskDto> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long taskId,
                                       @Valid @RequestBody UpdateTaskRequest request) {
        return ApiResponse.success(taskService.update(workspaceId, taskId, CurrentUser.id(jwt), request));
    }

    /**
     * 移动任务或调整看板排序
     * @param jwt
     * @param workspaceId
     * @param taskId
     * @param request
     * @return
     */
    @PatchMapping("/tasks/{taskId}/move")
    public ApiResponse<TaskDto> move(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                     @PathVariable Long taskId,
                                     @Valid @RequestBody MoveTaskRequest request) {
        return ApiResponse.success(taskService.move(workspaceId, taskId, CurrentUser.id(jwt), request));
    }

    /**
     * 删除任务
     * @param jwt
     * @param workspaceId
     * @param taskId
     * @return
     */
    @DeleteMapping("/tasks/{taskId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long taskId) {
        taskService.delete(workspaceId, taskId, CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }

    /**
     * 查询任务状态变更历史
     * @param jwt
     * @param workspaceId
     * @param taskId
     * @return
     */
    @GetMapping("/tasks/{taskId}/history")
    public ApiResponse<List<TaskHistoryDto>> history(@AuthenticationPrincipal Jwt jwt,
                                                     @PathVariable Long workspaceId,
                                                     @PathVariable Long taskId) {
        return ApiResponse.success(taskService.history(workspaceId, taskId, CurrentUser.id(jwt)));
    }
}
