package com.teamflow.member.dto;

import com.teamflow.domain.enums.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

/** 修改成员角色；OWNER 不能在角色接口中授予，必须走所有权转让。 */
public record UpdateMemberRoleRequest(@NotNull WorkspaceRole role) {
}
