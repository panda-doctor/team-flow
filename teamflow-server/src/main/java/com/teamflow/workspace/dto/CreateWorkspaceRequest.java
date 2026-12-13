package com.teamflow.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建工作区；创建者由认证主体决定，客户端不能指定。 */
public record CreateWorkspaceRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String description) {
}
