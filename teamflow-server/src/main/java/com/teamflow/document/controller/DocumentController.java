package com.teamflow.document.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.ratelimit.RateLimitedException;
import com.teamflow.common.ratelimit.RateLimitService;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.document.DocumentService;
import com.teamflow.document.dto.CreateDocumentRequest;
import com.teamflow.document.dto.DocumentDto;
import com.teamflow.document.dto.DocumentSummaryDto;
import com.teamflow.document.dto.UpdateDocumentRequest;
import com.teamflow.search.SearchService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Value;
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

import java.time.Duration;
import java.util.List;

/** 文档中心与检索接口，契约见 docs/API.md 第 7 节。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}")
public class DocumentController {

    private final DocumentService documentService;
    private final SearchService searchService;
    private final RateLimitService rateLimitService;
    private final int searchLimitPerMinute;

    public DocumentController(DocumentService documentService, SearchService searchService,
                              RateLimitService rateLimitService,
                              @Value("${app.rate-limit.search-per-minute:60}") int searchLimitPerMinute) {
        this.documentService = documentService;
        this.searchService = searchService;
        this.rateLimitService = rateLimitService;
        this.searchLimitPerMinute = searchLimitPerMinute;
    }

    /**
     * 文档分页列表
     */
    @GetMapping("/documents")
    public ApiResponse<PageResponse<DocumentSummaryDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                              @PathVariable Long workspaceId,
                                                              @RequestParam(required = false) Integer page,
                                                              @RequestParam(required = false) Integer size) {
        return ApiResponse.success(documentService.list(workspaceId, CurrentUser.id(jwt),
                PageQuery.of(page, size, null)));
    }

    /**
     * 创建文档
     */
    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentDto> create(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable Long workspaceId,
                                           @Valid @RequestBody CreateDocumentRequest request) {
        return ApiResponse.success(documentService.create(workspaceId, CurrentUser.id(jwt), request));
    }

    /**
     * 文档检索（按工作区隔离，按用户维度限流）
     */
    @GetMapping("/documents/search")
    public ApiResponse<PageResponse<DocumentSummaryDto>> search(@AuthenticationPrincipal Jwt jwt,
                                                                @PathVariable Long workspaceId,
                                                                @RequestParam String q,
                                                                @RequestParam(required = false) Integer page,
                                                                @RequestParam(required = false) Integer size) {
        Long userId = CurrentUser.id(jwt);
        String query = q == null ? "" : q.trim();
        if (query.isEmpty() || query.length() > 100) {
            throw new com.teamflow.common.error.BusinessException(
                    com.teamflow.common.error.ErrorCode.VALIDATION_ERROR, "搜索关键词长度需在 1-100 之间");
        }
        rateLimitService.tryConsume("rate:search:user:" + userId, searchLimitPerMinute, Duration.ofMinutes(1))
                .ifPresent(retryAfter -> {
                    throw new RateLimitedException(retryAfter);
                });
        return ApiResponse.success(searchService.search(workspaceId, userId, q, PageQuery.of(page, size, null)));
    }

    /**
     * 文档详情
     */
    @GetMapping("/documents/{documentId}")
    public ApiResponse<DocumentDto> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                        @PathVariable Long documentId) {
        return ApiResponse.success(documentService.get(workspaceId, documentId, CurrentUser.id(jwt)));
    }

    /**
     * 更新文档
     */
    @PutMapping("/documents/{documentId}")
    public ApiResponse<DocumentDto> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                           @PathVariable Long documentId,
                                           @Valid @RequestBody UpdateDocumentRequest request) {
        return ApiResponse.success(documentService.update(workspaceId, documentId, CurrentUser.id(jwt), request));
    }

    /**
     * 删除文档（作者或 MANAGER 及以上）
     */
    @DeleteMapping("/documents/{documentId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long documentId) {
        documentService.delete(workspaceId, documentId, CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }

    /**
     * 任务关联文档列表
     */
    @GetMapping("/tasks/{taskId}/documents")
    public ApiResponse<List<DocumentDto>> taskDocuments(@AuthenticationPrincipal Jwt jwt,
                                                        @PathVariable Long workspaceId,
                                                        @PathVariable Long taskId) {
        return ApiResponse.success(documentService.taskDocuments(workspaceId, taskId, CurrentUser.id(jwt)));
    }

    /**
     * 文档关联的任务 ID
     */
    @GetMapping("/documents/{documentId}/tasks")
    public ApiResponse<List<Long>> documentTasks(@AuthenticationPrincipal Jwt jwt,
                                                 @PathVariable Long workspaceId,
                                                 @PathVariable Long documentId) {
        return ApiResponse.success(documentService.documentTasks(workspaceId, documentId, CurrentUser.id(jwt)));
    }

    /**
     * 关联任务与文档（重复关联幂等）
     */
    @PostMapping("/tasks/{taskId}/documents/{documentId}")
    public ApiResponse<Void> link(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                  @PathVariable Long taskId, @PathVariable Long documentId) {
        documentService.link(workspaceId, taskId, documentId, CurrentUser.id(jwt));
        return ApiResponse.success(null);
    }

    /**
     * 解除任务与文档关联（重复解除幂等）
     */
    @DeleteMapping("/tasks/{taskId}/documents/{documentId}")
    public ResponseEntity<Void> unlink(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long taskId, @PathVariable Long documentId) {
        documentService.unlink(workspaceId, taskId, documentId, CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }
}
