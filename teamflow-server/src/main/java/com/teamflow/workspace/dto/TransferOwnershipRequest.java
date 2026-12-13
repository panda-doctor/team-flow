package com.teamflow.workspace.dto;

import jakarta.validation.constraints.NotNull;

/** 转让所有权：目标用户必须是当前工作区的有效成员。 */
public record TransferOwnershipRequest(@NotNull Long userId) {
}
