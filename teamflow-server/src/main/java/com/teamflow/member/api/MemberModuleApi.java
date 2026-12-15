package com.teamflow.member.api;

import com.teamflow.member.entity.WorkspaceMemberEntity;

import java.util.List;
import java.util.Optional;

/**
 * 成员模块跨模块 API。其他模块只能通过本接口查询或维护成员关系，不得直接访问 WorkspaceMemberMapper。
 */
public interface MemberModuleApi {

    Optional<WorkspaceMemberEntity> findActive(Long workspaceId, Long userId);

    Optional<WorkspaceMemberEntity> findActiveForUpdate(Long workspaceId, Long userId);

    boolean hasActiveMemberWithEmail(Long workspaceId, String email);

    List<Long> findActiveUserIds(Long workspaceId);

    int insert(WorkspaceMemberEntity member);

    int upsert(WorkspaceMemberEntity member);

    int updateRoleIfCurrent(Long workspaceId, Long userId, String expectedRole, String role);

    int softDeleteAllByWorkspace(Long workspaceId);
}
