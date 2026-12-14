package com.teamflow.member.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.MemberRow;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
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
import static org.mockito.ArgumentMatchers.anyString;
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

    private MemberService service;

    @BeforeEach
    void setUp() {
        service = new MemberService(memberMapper, access, sessionRegistry, auditService, memberRoleCache);
    }

    @Test
    void cannotGrantOwnerThroughRoleChange() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.OWNER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(memberMapper, never()).updateRole(1L, 200L, WorkspaceRole.OWNER.name());
    }

    @Test
    void cannotChangeOwnerRole() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.OWNER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void adminCannotModifyAnotherAdmin() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 200L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
    }

    @Test
    void adminCanChangePlainMemberRole() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(memberMapper.findActiveByWorkspace(1L)).thenReturn(List.of(memberRow(200L, "MANAGER")));

        service.changeRole(1L, 100L, 200L, WorkspaceRole.MANAGER);

        verify(memberMapper).updateRole(1L, 200L, WorkspaceRole.MANAGER.name());
    }

    @Test
    void cannotChangeOwnRole() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 100L)).thenReturn(member(100L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeRole(1L, 100L, 100L, WorkspaceRole.MEMBER));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void cannotRemoveOwner() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.OWNER));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.remove(1L, 100L, 200L));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(memberMapper, never()).softDelete(1L, 200L);
    }

    @Test
    void adminCannotRemoveAnotherAdmin() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.ADMIN));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.remove(1L, 100L, 200L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
    }

    @Test
    void adminCanRemoveMemberAndLeaveSelf() {
        when(access.requireAtLeast(1L, 100L, WorkspaceRole.ADMIN)).thenReturn(member(100L, WorkspaceRole.ADMIN));
        when(access.requireMember(1L, 200L)).thenReturn(member(200L, WorkspaceRole.MEMBER));
        when(access.requireMember(1L, 100L)).thenReturn(member(100L, WorkspaceRole.ADMIN));

        service.remove(1L, 100L, 200L);
        service.remove(1L, 100L, 100L);

        verify(memberMapper).softDelete(1L, 200L);
        verify(memberMapper).softDelete(1L, 100L);
        verify(sessionRegistry).closeUserSessions(200L);
        verify(sessionRegistry).closeUserSessions(100L);
        verify(memberMapper, never()).updateRole(1L, 200L, WorkspaceRole.OWNER.name());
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
