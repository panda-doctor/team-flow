package com.teamflow.workspace.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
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

import java.util.List;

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

    public WorkspaceService(WorkspaceMapper workspaceMapper, WorkspaceMemberMapper memberMapper,
                            WorkspaceAccess access, AuditService auditService, MemberRoleCache memberRoleCache) {
        this.workspaceMapper = workspaceMapper;
        this.memberMapper = memberMapper;
        this.access = access;
        this.auditService = auditService;
        this.memberRoleCache = memberRoleCache;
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
        WorkspaceMemberEntity actor = access.requireAtLeast(workspaceId, userId, WorkspaceRole.ADMIN);
        workspaceMapper.update(workspaceId, request.name().trim(), request.description());
        return WorkspaceDto.of(access.requireWorkspace(workspaceId), actor.getRole());
    }

    @Transactional
    public void delete(Long workspaceId, Long userId) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.OWNER);
        workspaceMapper.softDeleteProjects(workspaceId);
        workspaceMapper.softDeleteTasks(workspaceId);
        workspaceMapper.softDeleteComments(workspaceId);
        workspaceMapper.softDeleteDocuments(workspaceId);
        memberMapper.softDeleteAllByWorkspace(workspaceId);
        workspaceMapper.softDelete(workspaceId);
    }

    /**
     * 所有权转让：单事务内同步 workspaces.owner_id 与两条成员角色，
     * 规则见 docs/TECHNICAL_DESIGN.md 6.2.1（唯一 OWNER、原 OWNER 降为 ADMIN）。
     */
    @Transactional
    public WorkspaceDto transferOwnership(Long workspaceId, Long userId, TransferOwnershipRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.OWNER);
        Long targetUserId = request.userId();
        if (targetUserId.equals(userId)) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "不能把所有权转让给自己");
        }
        memberMapper.findActive(workspaceId, targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "目标用户不是工作区成员"));

        workspaceMapper.updateOwner(workspaceId, targetUserId);
        // 先降原 OWNER 再升级目标成员：uk_workspace_single_owner 要求任一时刻至多一个有效 OWNER
        memberMapper.updateRole(workspaceId, userId, WorkspaceRole.ADMIN.name());
        memberMapper.updateRole(workspaceId, targetUserId, WorkspaceRole.OWNER.name());
        memberRoleCache.evictAfterCommit(workspaceId, userId);
        memberRoleCache.evictAfterCommit(workspaceId, targetUserId);
        auditService.record(workspaceId, userId, "OWNERSHIP_TRANSFERRED", "WORKSPACE", workspaceId,
                java.util.Map.of("to", targetUserId));
        return WorkspaceDto.of(access.requireWorkspace(workspaceId), WorkspaceRole.ADMIN.name());
    }
}
