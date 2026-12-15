package com.teamflow.workspace.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.realtime.RealtimeSessionRegistry;
import com.teamflow.workspace.dto.CreateWorkspaceRequest;
import com.teamflow.workspace.dto.TransferOwnershipRequest;
import com.teamflow.workspace.dto.UpdateWorkspaceRequest;
import com.teamflow.workspace.dto.WorkspaceDto;
import com.teamflow.workspace.entity.WorkspaceEntity;
import com.teamflow.workspace.mapper.WorkspaceMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工作区模块入口：工作区 CRUD、租户边界校验与所有权转让。
 * 创建时自动写入 OWNER，删除为级联软删除。
 */
@Service
public class WorkspaceService {

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceMemberMapper memberMapper;
    private final WorkspaceAccess access;
    private final AuditService auditService;
    private final MemberRoleCache memberRoleCache;
    private final RealtimeSessionRegistry sessionRegistry;

    public WorkspaceService(WorkspaceMapper workspaceMapper, WorkspaceMemberMapper memberMapper,
                            WorkspaceAccess access, AuditService auditService, MemberRoleCache memberRoleCache,
                            RealtimeSessionRegistry sessionRegistry) {
        this.workspaceMapper = workspaceMapper;
        this.memberMapper = memberMapper;
        this.access = access;
        this.auditService = auditService;
        this.memberRoleCache = memberRoleCache;
        this.sessionRegistry = sessionRegistry;
    }

    @Transactional
    public WorkspaceDto create(Long userId, CreateWorkspaceRequest request) {
        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setName(request.name().trim());
        workspace.setDescription(request.description());
        workspace.setOwnerId(userId);
        workspaceMapper.insert(workspace);

        WorkspaceMemberEntity owner = new WorkspaceMemberEntity();
        owner.setWorkspaceId(workspace.getId());
        owner.setUserId(userId);
        owner.setRole(WorkspaceRole.OWNER.name());
        memberMapper.insert(owner);

        auditService.record(workspace.getId(), userId, "WORKSPACE_CREATED", "WORKSPACE", workspace.getId(),
                Map.of("name", workspace.getName()));
        return WorkspaceDto.of(access.requireWorkspace(workspace.getId()), WorkspaceRole.OWNER.name());
    }

    public List<WorkspaceDto> list(Long userId) {
        return workspaceMapper.findActiveByMember(userId).stream()
                .map(row -> new WorkspaceDto(row.getId(), row.getName(), row.getDescription(),
                        row.getOwnerId(), row.getRole(), row.getCreatedAt()))
                .toList();
    }

    public WorkspaceDto get(Long workspaceId, Long userId) {
        WorkspaceMemberEntity member = access.requireMember(workspaceId, userId);
        return WorkspaceDto.of(access.requireWorkspace(workspaceId), member.getRole());
    }

    @Transactional
    public WorkspaceDto update(Long workspaceId, Long userId, UpdateWorkspaceRequest request) {
        WorkspaceMemberEntity actor = access.requireAtLeastForUpdate(workspaceId, userId, WorkspaceRole.ADMIN);
        WorkspaceEntity before = access.requireWorkspace(workspaceId);
        workspaceMapper.update(workspaceId, request.name().trim(), request.description());
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("name", change(before.getName(), request.name().trim()));
        changes.put("description", change(before.getDescription(), request.description()));
        auditService.record(workspaceId, userId, "WORKSPACE_UPDATED", "WORKSPACE", workspaceId, changes);
        return WorkspaceDto.of(access.requireWorkspace(workspaceId), actor.getRole());
    }

    @Transactional
    public void delete(Long workspaceId, Long userId) {
        access.requireAtLeastForUpdate(workspaceId, userId, WorkspaceRole.OWNER);
        WorkspaceEntity workspace = access.requireWorkspace(workspaceId);
        List<Long> memberIds = memberMapper.findActiveByWorkspace(workspaceId).stream()
                .map(MemberRow::getUserId)
                .toList();
        workspaceMapper.softDeleteProjects(workspaceId);
        workspaceMapper.softDeleteTasks(workspaceId);
        workspaceMapper.softDeleteComments(workspaceId);
        workspaceMapper.softDeleteDocuments(workspaceId);
        memberMapper.softDeleteAllByWorkspace(workspaceId);
        workspaceMapper.softDelete(workspaceId);
        auditService.record(workspaceId, userId, "WORKSPACE_DELETED", "WORKSPACE", workspaceId,
                Map.of("name", workspace.getName()));
        closeSessionsAfterCommit(memberIds);
    }

    /**
     * 所有权转让：单事务内同步 workspaces.owner_id 与两条成员角色，
     * 规则见 docs/TECHNICAL_DESIGN.md 6.2.1（唯一 OWNER、原 OWNER 降为 ADMIN）。
     */
    @Transactional
    public WorkspaceDto transferOwnership(Long workspaceId, Long userId, TransferOwnershipRequest request) {
        WorkspaceMemberEntity owner = access.requireAtLeastForUpdate(workspaceId, userId, WorkspaceRole.OWNER);
        Long targetUserId = request.userId();
        if (targetUserId.equals(userId)) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能把所有权转让给自己");
        }
        WorkspaceMemberEntity target = access.requireMemberForUpdate(workspaceId, targetUserId);

        // 先降原 OWNER 再升级目标成员：uk_workspace_single_owner 要求任一时刻至多一个有效 OWNER
        if (memberMapper.updateRoleIfCurrent(workspaceId, userId, owner.getRole(),
                WorkspaceRole.ADMIN.name()) != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "成员角色已被变更，请刷新后重试");
        }
        if (memberMapper.updateRoleIfCurrent(workspaceId, targetUserId, target.getRole(),
                WorkspaceRole.OWNER.name()) != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "成员角色已被变更，请刷新后重试");
        }
        if (workspaceMapper.updateOwnerIfCurrent(workspaceId, owner.getUserId(), targetUserId) != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "工作区所有者已被变更，请刷新后重试");
        }
        memberRoleCache.evictAfterCommit(workspaceId, userId);
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, userId, "OWNERSHIP_TRANSFERRED", "WORKSPACE", workspaceId,
                java.util.Map.of("to", targetUserId));
        return WorkspaceDto.of(access.requireWorkspace(workspaceId), WorkspaceRole.ADMIN.name());
    }

    private void closeSessionsAfterCommit(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return;
        }
        Runnable close = () -> userIds.forEach(sessionRegistry::closeUserSessions);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    close.run();
                }
            });
        } else {
            close.run();
        }
    }

    private static Map<String, Object> change(Object oldValue, Object newValue) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("old", oldValue);
        diff.put("new", newValue);
        return diff;
    }
}
