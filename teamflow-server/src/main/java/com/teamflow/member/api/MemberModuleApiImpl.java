package com.teamflow.member.api;

import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class MemberModuleApiImpl implements MemberModuleApi {

    private final WorkspaceMemberMapper mapper;

    public MemberModuleApiImpl(WorkspaceMemberMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<WorkspaceMemberEntity> findActive(Long workspaceId, Long userId) {
        return mapper.findActive(workspaceId, userId);
    }

    @Override
    public Optional<WorkspaceMemberEntity> findActiveForUpdate(Long workspaceId, Long userId) {
        return mapper.findActiveForUpdate(workspaceId, userId);
    }

    @Override
    public boolean hasActiveMemberWithEmail(Long workspaceId, String email) {
        return mapper.findActiveByWorkspace(workspaceId).stream()
                .map(MemberRow::getEmail)
                .anyMatch(candidate -> candidate != null && candidate.equalsIgnoreCase(email));
    }

    @Override
    public List<Long> findActiveUserIds(Long workspaceId) {
        return mapper.findActiveByWorkspace(workspaceId).stream()
                .map(MemberRow::getUserId)
                .toList();
    }

    @Override
    public int insert(WorkspaceMemberEntity member) {
        return mapper.insert(member);
    }

    @Override
    public int upsert(WorkspaceMemberEntity member) {
        return mapper.upsert(member);
    }

    @Override
    public int updateRoleIfCurrent(Long workspaceId, Long userId, String expectedRole, String role) {
        return mapper.updateRoleIfCurrent(workspaceId, userId, expectedRole, role);
    }

    @Override
    public int softDeleteAllByWorkspace(Long workspaceId) {
        return mapper.softDeleteAllByWorkspace(workspaceId);
    }
}
