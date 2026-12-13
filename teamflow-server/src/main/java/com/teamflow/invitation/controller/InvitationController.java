package com.teamflow.invitation.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.invitation.dto.CreateInvitationRequest;
import com.teamflow.invitation.dto.InvitationCreatedDto;
import com.teamflow.invitation.dto.InvitationDto;
import com.teamflow.invitation.service.InvitationService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 工作区邀请接口（需要 ADMIN 及以上），契约见 docs/API.md 3.2。 */
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/invitations")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    /**
     * 创建成员邀请，返回一次性邀请令牌
     * @param jwt
     * @param workspaceId
     * @param request
     * @return
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InvitationCreatedDto> create(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable Long workspaceId,
                                                    @Valid @RequestBody CreateInvitationRequest request) {
        return ApiResponse.success(invitationService.create(workspaceId, CurrentUser.id(jwt), request));
    }

    /**
     * 查询工作区待处理邀请
     * @param jwt
     * @param workspaceId
     * @return
     */
    @GetMapping
    public ApiResponse<List<InvitationDto>> list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId) {
        return ApiResponse.success(invitationService.list(workspaceId, CurrentUser.id(jwt)));
    }

    /**
     * 撤销工作区邀请
     * @param jwt
     * @param workspaceId
     * @param invitationId
     * @return
     */
    @DeleteMapping("/{invitationId}")
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable Long workspaceId,
                                       @PathVariable Long invitationId) {
        invitationService.revoke(workspaceId, CurrentUser.id(jwt), invitationId);
        return ResponseEntity.noContent().build();
    }
}
