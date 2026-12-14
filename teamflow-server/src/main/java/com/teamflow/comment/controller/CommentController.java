package com.teamflow.comment.controller;

import com.teamflow.comment.CommentService;
import com.teamflow.comment.dto.CommentDto;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 任务评论接口，契约见 docs/API.md 第 6 节。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/tasks/{taskId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    /**
     * 评论分页列表（含已删除占位）
     */
    @GetMapping
    public ApiResponse<PageResponse<CommentDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable Long workspaceId,
                                                      @PathVariable Long taskId,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer size) {
        return ApiResponse.success(commentService.list(workspaceId, taskId, CurrentUser.id(jwt),
                PageQuery.of(page, size, null)));
    }

    /**
     * 创建评论
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CommentDto> create(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long workspaceId,
                                          @PathVariable Long taskId,
                                          @Valid @RequestBody CreateCommentRequest request) {
        return ApiResponse.success(commentService.create(workspaceId, taskId, CurrentUser.id(jwt), request));
    }

    /**
     * 删除评论（作者或 ADMIN 及以上）
     */
    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt,
                                       @PathVariable Long workspaceId,
                                       @PathVariable Long taskId,
                                       @PathVariable Long commentId) {
        commentService.delete(workspaceId, taskId, CurrentUser.id(jwt), commentId);
        return ResponseEntity.noContent().build();
    }
}
