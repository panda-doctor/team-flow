package com.teamflow.workspace.security;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.workspace.entity.WorkspaceEntity;
import com.teamflow.workspace.mapper.WorkspaceMapper;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 工作区级权限判定（多租户边界）。
 * 非成员一律按 404 处理，不暴露其他租户资源是否存在；成员但角色不足返回 403。
 */
@Service
public class WorkspaceAccess {

    private static final Map<WorkspaceRole, Integer> RANK = Map.of(
            WorkspaceRole.VIEWER, 1,
            WorkspaceRole.MEMBER, 2,
            WorkspaceRole.MANAGER, 3,
            WorkspaceRole.ADMIN, 4,
            WorkspaceRole.OWNER, 5);

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceMemberMapper memberMapper;
    private final MemberRoleCache memberRoleCache;

    public WorkspaceAccess(WorkspaceMapper workspaceMapper, WorkspaceMemberMapper memberMapper,
                           MemberRoleCache memberRoleCache) {
        this.workspaceMapper = workspaceMapper;
        this.memberMapper = memberMapper;
        this.memberRoleCache = memberRoleCache;
    }

    public WorkspaceEntity requireWorkspace(Long workspaceId) {
        return workspaceMapper.findActiveById(workspaceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "工作区不存在"));
    }

    /** 要求是工作区成员，返回成员关系；非成员与不存在都返回 404。 */
    public WorkspaceMemberEntity requireMember(Long workspaceId, Long userId) {
        requireWorkspace(workspaceId);
        var cachedRole = memberRoleCache.role(workspaceId, userId);
        if (cachedRole.isPresent()) {
            WorkspaceMemberEntity cached = new WorkspaceMemberEntity();
            cached.setWorkspaceId(workspaceId);
            cached.setUserId(userId);
            cached.setRole(cachedRole.get());
            return cached;
        }
        WorkspaceMemberEntity member = memberMapper.findActive(workspaceId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "工作区不存在"));
        memberRoleCache.put(workspaceId, userId, member.getRole());
        return member;
    }

    /** 要求成员角色不低于 minimum，否则 403。 */
    public WorkspaceMemberEntity requireAtLeast(Long workspaceId, Long userId, WorkspaceRole minimum) {
        WorkspaceMemberEntity member = requireMember(workspaceId, userId);
        WorkspaceRole role = WorkspaceRole.valueOf(member.getRole());
        if (RANK.get(role) < RANK.get(minimum)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作");
        }
        return member;
    }

    public static boolean isAtLeast(String role, WorkspaceRole minimum) {
        return RANK.get(WorkspaceRole.valueOf(role)) >= RANK.get(minimum);
    }
}
