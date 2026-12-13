package com.teamflow.invitation.dto;

import com.teamflow.domain.enums.WorkspaceRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 创建邀请；角色不能是 OWNER。 */
public record CreateInvitationRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull WorkspaceRole role) {
}
