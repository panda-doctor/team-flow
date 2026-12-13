package com.teamflow.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改工作区基础信息；不包含 owner，所有权只能通过 transfer-ownership 变更。 */
public record UpdateWorkspaceRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String description) {
}
