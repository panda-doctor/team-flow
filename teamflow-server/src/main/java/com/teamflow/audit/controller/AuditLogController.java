package com.teamflow.audit.controller;

import com.teamflow.audit.AuditService;
import com.teamflow.audit.dto.AuditLogDto;
import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 审计日志查询，仅 OWNER/ADMIN 可读。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/audit-logs")
public class AuditLogController {

    private final AuditService auditService;

    public AuditLogController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * 工作区审计日志分页
     */
    @GetMapping
    public ApiResponse<PageResponse<AuditLogDto>> list(@AuthenticationPrincipal Jwt jwt,
                                                       @PathVariable Long workspaceId,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer size) {
        return ApiResponse.success(auditService.list(workspaceId, CurrentUser.id(jwt),
                PageQuery.of(page, size, null)));
    }
}
