package com.teamflow.member.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import com.teamflow.realtime.RealtimeSessionRegistry;
import com.teamflow.workspace.cache.MemberRoleCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private RealtimeSessionRegistry sessionRegistry;
    @Mock
    private AuditService auditService;
    @Mock
    private MemberRoleCache memberRoleCache;
    @Mock
    private TaskMapper taskMapper;
    @Mock
    private OutboxService outboxService;

    private MemberService service;

    @BeforeEach
    void setUp() {
        service = new MemberService(memberMapper, access, sessionRegistry, auditService, memberRoleCache,
                taskMapper, outboxService);
    }

    @Test
    void cannotGrantOwnerThroughRoleChange() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.OWNER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(memberMapper, never()).updateRoleIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.OWNER.name());
    }

    @Test
    void cannotChangeOwnerRole() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.OWNER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void adminCannotModifyAnotherAdmin() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
    }

    @Test
    void adminCanChangePlainMemberRole() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(memberMapper.updateRoleIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.MANAGER.name())).thenReturn(1);
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of(memberRow(200L, "MANAGER")));

        service.changeRole(1L, 100L, 200L, WorkspaceRole.MANAGER);

        verify(memberMapper).updateRoleIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.MANAGER.name());
        verify(outboxService).append(eq("MEMBER_ROLE_CHANGED"), eq(1L), eq("MEMBER"), eq(200L), eq(100L),
                eq(List.of(200L)), anyMap());
    }

    @Test
    void cannotChangeOwnRole() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 100L)).thenReturn(member(100L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 100L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void cannotRemoveOwner() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.OWNER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.remove(1L, 100L, 200L));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(memberMapper, never()).softDeleteIfCurrent(1L, 200L, WorkspaceRole.OWNER.name());
    }

    @Test
    void adminCannotRemoveAnotherAdmin() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.remove(1L, 100L, 200L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
    }

    @Test
    void adminCanRemoveMemberAndLeaveSelf() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(access.requireMemberForUpdate(1L, 100L)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(memberMapper.softDeleteIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name())).thenReturn(1);
        when(memberMapper.softDeleteIfCurrent(1L, 100L, WorkspaceRole.ADMIN.name())).thenReturn(1);

        service.remove(1L, 100L, 200L);
        service.remove(1L, 100L, 100L);

        verify(memberMapper).softDeleteIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name());
        verify(memberMapper).softDeleteIfCurrent(1L, 100L, WorkspaceRole.ADMIN.name());
        verify(sessionRegistry).closeUserSessions(200L);
        verify(sessionRegistry).closeUserSessions(100L);
        verify(memberMapper, never()).updateRoleIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.OWNER.name());
    }

    @Test
    void removingMemberClearsActiveTaskAssigneesWithAuditAndOutbox() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(memberMapper.softDeleteIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name())).thenReturn(1);
        TaskEntity task = new TaskEntity();
        task.setId(50L);
        task.setTitle("Assigned task");
        when(taskMapper.clearAssignee(1L, 200L)).thenReturn(List.of(task));

        service.remove(1L, 100L, 200L);

        verify(taskMapper).clearAssignee(1L, 200L);
        verify(auditService).record(eq(1L), eq(100L), eq("TASK_ASSIGNEE_CLEARED"), eq("TASK"), eq(50L),
                anyMap());
        verify(outboxService).append(eq("TASK_ASSIGNEE_CLEARED"), eq(1L), eq("TASK"), eq(50L), eq(100L),
                anyList(), anyMap());
        verify(memberMapper).softDeleteIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name());
    }

    @Test
    void staleTargetRoleReturnsConflictInsteadOfSilentUpdate() {
        when(access.requireAtLeastForUpdate(1L, 100L, WorkspaceRole.ADMIN))
                .thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMemberForUpdate(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(memberMapper.updateRoleIfCurrent(1L, 200L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.MANAGER.name())).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.MANAGER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(memberRoleCache, never()).evictAfterCommit(1L, 200L);
    }

    private static WorkspaceMemberEntity member(Long userId, WorkspaceRole role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(1L);
        entity.setUserId(userId);
        entity.setRole(role.name());
        return entity;
    }

    private static MemberRow memberRow(Long userId, String role) {
        MemberRow row = new MemberRow();
        row.setUserId(userId);
        row.setEmail("bob@example.com");
        row.setDisplayName("Bob");
        row.setRole(role);
        return row;
    }
}
