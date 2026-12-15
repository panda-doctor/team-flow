package com.teamflow.invitation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 接受邀请请求：token 只通过请求体传递，避免进入 URL 与访问日志。 */
public record AcceptInvitationRequest(
        @NotBlank @Size(max = 256) String token) {
}
