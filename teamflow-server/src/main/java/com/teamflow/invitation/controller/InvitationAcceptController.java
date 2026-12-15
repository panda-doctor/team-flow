package com.teamflow.invitation.controller;

import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.security.CurrentUser;
import com.teamflow.invitation.dto.AcceptInvitationRequest;
import com.teamflow.invitation.service.InvitationService;
import com.teamflow.workspace.dto.WorkspaceDto;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 接受邀请：登录用户且邮箱必须与邀请一致，成功返回加入的工作区。 */
@RestController
@RequestMapping("/api/invitations")
public class InvitationAcceptController {

    private final InvitationService invitationService;

    public InvitationAcceptController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    /**
     * 接受邀请并加入工作区
     */
    @PostMapping("/accept")
    public ApiResponse<WorkspaceDto> accept(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody AcceptInvitationRequest request) {
        return ApiResponse.success(invitationService.accept(request.token(), CurrentUser.id(jwt)));
    }
}
