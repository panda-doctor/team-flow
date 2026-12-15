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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private AuditService auditService;
    @Mock
    private MemberRoleCache memberRoleCache;
    @Mock
    private RealtimeSessionRegistry sessionRegistry;

    private WorkspaceService service;

    @BeforeEach
    void setUp() {
        service = new WorkspaceService(workspaceMapper, memberMapper, access, auditService, memberRoleCache,
                sessionRegistry);
    }

    @Test
    void createInsertsWorkspaceAndOwnerMembership() {
        when(workspaceMapper.insert(any())).thenAnswer(invocation -> {
            WorkspaceEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return 1;
        });
        when(access.requireWorkspace(10L)).thenReturn(workspace(10L, "Team", 1L));

        WorkspaceDto dto = service.create(1L, new CreateWorkspaceRequest(" Team ", "desc"));

        assertEquals(10L, dto.id());
        assertEquals(WorkspaceRole.OWNER.name(), dto.role());
        ArgumentCaptor<WorkspaceMemberEntity> member = ArgumentCaptor.forClass(WorkspaceMemberEntity.class);
        verify(memberMapper).insert(member.capture());
        assertEquals(1L, member.getValue().getUserId());
        assertEquals(WorkspaceRole.OWNER.name(), member.getValue().getRole());
    }

    @Test
    void updateRequiresAdminAndWritesName() {
        when(access.requireAtLeastForUpdate(10L, 1L, WorkspaceRole.ADMIN)).thenReturn(member(1L, WorkspaceRole.ADMIN));
        when(access.requireWorkspace(10L)).thenReturn(workspace(10L, "Renamed", 1L));

        service.update(10L, 1L, new UpdateWorkspaceRequest("Renamed", null));

        verify(workspaceMapper).update(10L, "Renamed", null);
    }

    @Test
    void deleteCascadesSoftDeletesForChildrenAndMembers() {
        when(access.requireAtLeastForUpdate(10L, 1L, WorkspaceRole.OWNER)).thenReturn(member(1L, WorkspaceRole.OWNER));
        when(access.requireWorkspace(10L)).thenReturn(workspace(10L, "Team", 1L));
        MemberRow row = new MemberRow();
        row.setUserId(1L);
        when(memberMapper.findActiveByWorkspace(10L)).thenReturn(List.of(row));

        service.delete(10L, 1L);

        verify(workspaceMapper).softDeleteProjects(10L);
        verify(workspaceMapper).softDeleteTasks(10L);
        verify(workspaceMapper).softDeleteComments(10L);
        verify(workspaceMapper).softDeleteDocuments(10L);
        verify(memberMapper).softDeleteAllByWorkspace(10L);
        verify(workspaceMapper).softDelete(10L);
        verify(sessionRegistry).closeUserSessions(1L);
    }

    @Test
    void transferRejectsSelfAndNonMember() {
        when(access.requireAtLeastForUpdate(10L, 1L, WorkspaceRole.OWNER)).thenReturn(member(1L, WorkspaceRole.OWNER));

        BusinessException self = assertThrows(BusinessException.class,
                () -> service.transferOwnership(10L, 1L, new TransferOwnershipRequest(1L)));
        assertEquals(ErrorCode.BUSINESS_CONFLICT, self.errorCode());

        when(access.requireMemberForUpdate(10L, 2L))
                .thenThrow(new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "工作区不存在"));
        BusinessException outsider = assertThrows(BusinessException.class,
                () -> service.transferOwnership(10L, 1L, new TransferOwnershipRequest(2L)));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, outsider.errorCode());
        verify(workspaceMapper, never()).updateOwnerIfCurrent(anyLong(), anyLong(), anyLong());
    }

    @Test
    void transferMovesOwnerAndDemotesPreviousOwner() {
        when(access.requireAtLeastForUpdate(10L, 1L, WorkspaceRole.OWNER)).thenReturn(member(1L, WorkspaceRole.OWNER));
        when(access.requireMemberForUpdate(10L, 2L)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(memberMapper.updateRoleIfCurrent(10L, 1L, WorkspaceRole.OWNER.name(),
                WorkspaceRole.ADMIN.name())).thenReturn(1);
        when(memberMapper.updateRoleIfCurrent(10L, 2L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.OWNER.name())).thenReturn(1);
        when(workspaceMapper.updateOwnerIfCurrent(10L, 1L, 2L)).thenReturn(1);
        when(access.requireWorkspace(10L)).thenReturn(workspace(10L, "Team", 2L));

        WorkspaceDto dto = service.transferOwnership(10L, 1L, new TransferOwnershipRequest(2L));

        verify(workspaceMapper).updateOwnerIfCurrent(10L, 1L, 2L);
        InOrder order = inOrder(memberMapper);
        order.verify(memberMapper).updateRoleIfCurrent(10L, 1L, WorkspaceRole.OWNER.name(),
                WorkspaceRole.ADMIN.name());
        order.verify(memberMapper).updateRoleIfCurrent(10L, 2L, WorkspaceRole.MEMBER.name(),
                WorkspaceRole.OWNER.name());
        assertEquals(WorkspaceRole.ADMIN.name(), dto.role());
    }

    private static WorkspaceEntity workspace(Long id, String name, Long ownerId) {
        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setId(id);
        entity.setName(name);
        entity.setOwnerId(ownerId);
        return entity;
    }

    private static WorkspaceMemberEntity member(Long userId, WorkspaceRole role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(10L);
        entity.setUserId(userId);
        entity.setRole(role.name());
        return entity;
    }
}
