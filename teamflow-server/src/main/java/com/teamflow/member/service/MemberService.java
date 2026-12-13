package com.teamflow.member.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.dto.MemberDto;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 成员管理：OWNER 不可被修改或移除；ADMIN 不能管理其他 ADMIN；
 * 角色变更与移除统一经过 WorkspaceAccess 校验，见 docs/TECHNICAL_DESIGN.md 6.2.1。
 */
@Service
public class MemberService {

    private final WorkspaceMemberMapper memberMapper;
    private final WorkspaceAccess access;

    public MemberService(WorkspaceMemberMapper memberMapper, WorkspaceAccess access) {
        this.memberMapper = memberMapper;
        this.access = access;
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
    }
}
