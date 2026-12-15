package com.teamflow.project.service;

import com.teamflow.common.api.PageResponse;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.domain.enums.ProjectStatus;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.project.dto.CreateProjectRequest;
import com.teamflow.project.dto.ProjectDto;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private AuditService auditService;

    private ProjectService service;

    @BeforeEach
    void setUp() {
        service = new ProjectService(projectMapper, access, auditService);
    }

    @Test
    void createRequiresManagerAndDefaultsToActive() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MANAGER)).thenReturn(member(2L, WorkspaceRole.MANAGER));
        when(projectMapper.insert(any())).thenAnswer(invocation -> {
            ProjectEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return 1;
        });
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project(10L, "ACTIVE")));

        ProjectDto created = service.create(1L, 2L, new CreateProjectRequest(" Website ", null, null));

        ArgumentCaptor<ProjectEntity> captor = ArgumentCaptor.forClass(ProjectEntity.class);
        verify(projectMapper).insert(captor.capture());
        assertEquals("Website", captor.getValue().getName());
        assertEquals(ProjectStatus.ACTIVE.name(), captor.getValue().getStatus());
        assertEquals("ACTIVE", created.status());
    }

    @Test
    void listUsesPaginationAndStatusFilter() {
        when(access.requireMember(1L, 2L)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(projectMapper.count(1L, "ACTIVE")).thenReturn(1L);
        when(projectMapper.findPage(1L, "ACTIVE", "created_at DESC, id ASC", 20, 0L))
                .thenReturn(List.of(project(10L, "ACTIVE")));

        PageResponse<ProjectDto> page = service.list(1L, 2L, PageQuery.of(0, 20, null), ProjectStatus.ACTIVE);

        assertEquals(1, page.items().size());
        assertEquals(1L, page.total());
        verify(projectMapper).findPage(1L, "ACTIVE", "created_at DESC, id ASC", 20, 0L);
    }

    @Test
    void deleteCascadesTasksBeforeProject() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MANAGER)).thenReturn(member(2L, WorkspaceRole.MANAGER));
        when(projectMapper.findActiveForUpdate(1L, 10L)).thenReturn(Optional.of(project(10L, "ACTIVE")));
        when(projectMapper.softDelete(1L, 10L)).thenReturn(1);

        service.delete(1L, 10L, 2L);

        InOrder order = inOrder(projectMapper);
        order.verify(projectMapper).findActiveForUpdate(1L, 10L);
        order.verify(projectMapper).softDeleteTasks(1L, 10L);
        order.verify(projectMapper).softDelete(1L, 10L);
    }

    @Test
    void deleteReturns404WhenConcurrentDeleteAlreadyWon() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MANAGER)).thenReturn(member(2L, WorkspaceRole.MANAGER));
        when(projectMapper.findActiveForUpdate(1L, 10L)).thenReturn(Optional.of(project(10L, "ACTIVE")));
        when(projectMapper.softDelete(1L, 10L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(1L, 10L, 2L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
        verifyNoInteractions(auditService);
    }

    @Test
    void getReturns404WhenProjectMissing() {
        when(access.requireMember(1L, 2L)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(projectMapper.findActive(1L, 99L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.get(1L, 99L, 2L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
    }

    @Test
    void viewerCannotCreateProject() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MANAGER))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        assertThrows(BusinessException.class,
                () -> service.create(1L, 3L, new CreateProjectRequest("P", null, null)));
        verify(projectMapper, never()).insert(any());
    }

    private static ProjectEntity project(Long id, String status) {
        ProjectEntity entity = new ProjectEntity();
        entity.setId(id);
        entity.setWorkspaceId(1L);
        entity.setName("Website");
        entity.setStatus(status);
        return entity;
    }

    private static WorkspaceMemberEntity member(Long userId, WorkspaceRole role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(1L);
        entity.setUserId(userId);
        entity.setRole(role.name());
        return entity;
    }
}
