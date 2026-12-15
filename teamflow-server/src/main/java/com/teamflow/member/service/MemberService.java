package com.teamflow.member.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.dto.MemberDto;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.realtime.RealtimeSessionRegistry;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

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
    private final TaskMapper taskMapper;
    private final OutboxService outboxService;

    public MemberService(WorkspaceMemberMapper memberMapper, WorkspaceAccess access,
                         RealtimeSessionRegistry sessionRegistry, AuditService auditService,
                         MemberRoleCache memberRoleCache, TaskMapper taskMapper, OutboxService outboxService) {
        this.memberMapper = memberMapper;
        this.access = access;
        this.sessionRegistry = sessionRegistry;
        this.auditService = auditService;
        this.memberRoleCache = memberRoleCache;
        this.taskMapper = taskMapper;
        this.outboxService = outboxService;
    }

    public List<MemberDto> list(Long workspaceId, Long actorId) {
        access.requireMember(workspaceId, actorId);
        return memberMapper.findActiveByWorkspace(workspaceId).stream().map(MemberDto::from).toList();
    }

    @Transactional
    public MemberDto changeRole(Long workspaceId, Long actorId, Long targetUserId, WorkspaceRole newRole) {
        WorkspaceMemberEntity actor = access.requireAtLeastForUpdate(workspaceId, actorId, WorkspaceRole.ADMIN);
        WorkspaceMemberEntity target = access.requireMemberForUpdate(workspaceId, targetUserId);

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

        if (memberMapper.updateRoleIfCurrent(workspaceId, targetUserId, target.getRole(), newRole.name()) != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "成员角色已被变更，请刷新后重试");
        }
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, actorId, "MEMBER_ROLE_CHANGED", "MEMBER", targetUserId,
                java.util.Map.of("from", target.getRole(), "to", newRole.name()));
        outboxService.append("MEMBER_ROLE_CHANGED", workspaceId, "MEMBER", targetUserId, actorId,
                List.of(targetUserId), Map.of(
                        "message", "你的工作区角色已变更为 " + newRole.name(),
                        "memberId", targetUserId,
                        "from", target.getRole(),
                        "to", newRole.name()));
        return memberMapper.findActiveByWorkspace(workspaceId).stream()
                .filter(row -> row.getUserId().equals(targetUserId))
                .findFirst()
                .map(MemberDto::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "成员不存在"));
    }

    @Transactional
    public void remove(Long workspaceId, Long actorId, Long targetUserId) {
        WorkspaceMemberEntity actor = access.requireAtLeastForUpdate(workspaceId, actorId, WorkspaceRole.ADMIN);
        WorkspaceMemberEntity target = access.requireMemberForUpdate(workspaceId, targetUserId);

        if (WorkspaceRole.OWNER.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能移除 OWNER，请先转让所有权");
        }
        boolean self = actor.getUserId().equals(target.getUserId());
        if (!self && WorkspaceRole.ADMIN.name().equals(actor.getRole())
                && WorkspaceRole.ADMIN.name().equals(target.getRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "ADMIN 不能移除其他 ADMIN");
        }

        if (memberMapper.softDeleteIfCurrent(workspaceId, targetUserId, target.getRole()) != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "成员状态已被变更，请刷新后重试");
        }
        for (TaskEntity task : taskMapper.clearAssignee(workspaceId, targetUserId)) {
            auditService.record(workspaceId, actorId, "TASK_ASSIGNEE_CLEARED", "TASK", task.getId(),
                    Map.of("title", task.getTitle(), "assigneeId", targetUserId));
            outboxService.append("TASK_ASSIGNEE_CLEARED", workspaceId, "TASK", task.getId(), actorId,
                    List.of(), Map.of("message", "任务「" + task.getTitle() + "」负责人已被移除",
                            "taskId", task.getId(), "title", task.getTitle(), "assigneeId", targetUserId));
        }
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, actorId, "MEMBER_REMOVED", "MEMBER", targetUserId,
                Map.of("role", target.getRole()));
        // 关闭被移除用户的实时会话，避免旧订阅继续接收工作区事件
        sessionRegistry.closeUserSessions(targetUserId);
    }
}
