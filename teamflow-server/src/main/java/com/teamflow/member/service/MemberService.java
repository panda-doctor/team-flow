package com.teamflow.member.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.dto.MemberDto;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.realtime.RealtimeSessionRegistry;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 成员模块入口：工作区成员列表、角色调整与成员移除。
 * OWNER 不可被修改或移除；ADMIN 不能管理其他 ADMIN；角色变更统一经过 WorkspaceAccess 校验。
 */
@Service
public class MemberService {

    private final WorkspaceMemberMapper memberMapper;
    private final WorkspaceAccess access;
    private final RealtimeSessionRegistry sessionRegistry;
    private final AuditService auditService;
    private final MemberRoleCache memberRoleCache;

    public MemberService(WorkspaceMemberMapper memberMapper, WorkspaceAccess access,
                         RealtimeSessionRegistry sessionRegistry, AuditService auditService,
                         MemberRoleCache memberRoleCache) {
        this.memberMapper = memberMapper;
        this.access = access;
        this.sessionRegistry = sessionRegistry;
        this.auditService = auditService;
        this.memberRoleCache = memberRoleCache;
    }

    public List<MemberDto> list(Long workspaceId, Long actorId) {
        access.requireMember(workspaceId, actorId);
        return memberMapper.findActiveByWorkspace(workspaceId).stream().map(MemberDto::from).toList();
    }

    @Transactional
    public MemberDto changeRole(Long workspaceId, Long actorId, Long targetUserId, WorkspaceRole newRole) {
        WorkspaceMemberEntity actor = access.requireAtLeast(workspaceId, actorId, WorkspaceRole.ADMIN);
        WorkspaceMemberEntity target = access.requireMember(workspaceId, targetUserId);

        if (newRole == WorkspaceRole.OWNER) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "OWNER 只能通过所有权转让获得");
        }
        if (WorkspaceRole.OWNER.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能修改 OWNER 的角色");
        }
        if (actor.getUserId().equals(target.getUserId())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能修改自己的角色");
        }
        if (WorkspaceRole.ADMIN.name().equals(actor.getRole())
                && WorkspaceRole.ADMIN.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "ADMIN 不能修改其他 ADMIN");
        }

        memberMapper.updateRole(workspaceId, targetUserId, newRole.name());
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, actorId, "MEMBER_ROLE_CHANGED", "MEMBER", targetUserId,
                java.util.Map.of("from", target.getRole(), "to", newRole.name()));
        return memberMapper.findActiveByWorkspace(workspaceId).stream()
                .filter(row -> row.getUserId().equals(targetUserId))
                .findFirst()
                .map(MemberDto::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "成员不存在"));
    }

    @Transactional
    public void remove(Long workspaceId, Long actorId, Long targetUserId) {
        WorkspaceMemberEntity actor = access.requireAtLeast(workspaceId, actorId, WorkspaceRole.ADMIN);
        WorkspaceMemberEntity target = access.requireMember(workspaceId, targetUserId);

        if (WorkspaceRole.OWNER.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能移除 OWNER，请先转让所有权");
        }
        boolean self = actor.getUserId().equals(target.getUserId());
        if (!self && WorkspaceRole.ADMIN.name().equals(actor.getRole())
                && WorkspaceRole.ADMIN.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "ADMIN 不能移除其他 ADMIN");
        }

        memberMapper.softDelete(workspaceId, targetUserId);
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, actorId, "MEMBER_REMOVED", "MEMBER", targetUserId,
                java.util.Map.of("role", target.getRole()));
        // 关闭被移除用户的实时会话，避免旧订阅继续接收工作区事件
        sessionRegistry.closeUserSessions(targetUserId);
    }
}
