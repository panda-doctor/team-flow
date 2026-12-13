package com.teamflow.domain.enums;

/** 工作区固定角色；MVP 不支持自定义角色，权限矩阵见 docs/TECHNICAL_DESIGN.md 6.2。 */
public enum WorkspaceRole {
    OWNER,
    ADMIN,
    MANAGER,
    MEMBER,
    VIEWER
}
