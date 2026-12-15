package com.teamflow.workspace.security;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.workspace.entity.WorkspaceEntity;
import com.teamflow.workspace.mapper.WorkspaceMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceAccessTest {

    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceMemberMapper memberMapper;

    private WorkspaceAccess access;

    @BeforeEach
    void setUp() {
        access = new WorkspaceAccess(workspaceMapper, memberMapper);
    }

    @Test
    void roleRevocationTakesEffectOnTheNextDatabaseRead() {
        when(workspaceMapper.findActiveById(1L)).thenReturn(Optional.of(workspace()));
        when(memberMapper.findActive(1L, 2L))
                .thenReturn(Optional.of(member("MEMBER")), Optional.of(member("VIEWER")));

        assertEquals("MEMBER", access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER).getRole());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
        verify(memberMapper, times(2)).findActive(1L, 2L);
    }

    @Test
    void sensitiveWriteLocksWorkspaceBeforeReadingFreshMember() {
        when(workspaceMapper.findActiveForUpdate(1L)).thenReturn(Optional.of(workspace()));
        when(memberMapper.findActiveForUpdate(1L, 2L)).thenReturn(Optional.of(member("ADMIN")));

        assertEquals("ADMIN", access.requireAtLeastForUpdate(1L, 2L, WorkspaceRole.ADMIN).getRole());
        verify(workspaceMapper).findActiveForUpdate(1L);
        verify(memberMapper).findActiveForUpdate(1L, 2L);
        verify(memberMapper, never()).findActive(1L, 2L);
    }

    @Test
    void deletedWorkspaceAuditIsVisibleOnlyToLastOwner() {
        WorkspaceEntity deleted = workspace();
        deleted.setOwnerId(2L);
        deleted.setDeletedAt(java.time.Instant.now());
        when(workspaceMapper.findAnyById(1L)).thenReturn(Optional.of(deleted));

        access.requireAuditReader(1L, 2L);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> access.requireAuditReader(1L, 3L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
        verify(memberMapper, never()).findActive(1L, 3L);
    }

    private static WorkspaceEntity workspace() {
        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setId(1L);
        return entity;
    }

    private static WorkspaceMemberEntity member(String role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(1L);
        entity.setUserId(2L);
        entity.setRole(role);
        return entity;
    }
}
