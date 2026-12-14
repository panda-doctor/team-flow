package com.teamflow.task.service;

import com.teamflow.common.error.BusinessException;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.domain.enums.TaskPriority;
import com.teamflow.domain.enums.TaskStatus;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.task.dto.CreateTaskRequest;
import com.teamflow.task.dto.MoveTaskRequest;
import com.teamflow.task.dto.TaskDto;
import com.teamflow.task.dto.UpdateTaskRequest;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.ColumnTask;
import com.teamflow.task.mapper.TaskHistoryMapper;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskMapper taskMapper;
    @Mock
    private TaskHistoryMapper historyMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private OutboxService outboxService;
    @Mock
    private AuditService auditService;

    private TaskService service;

    @BeforeEach
    void setUp() {
        service = new TaskService(taskMapper, historyMapper, projectMapper, memberMapper, access, outboxService,
                auditService);
    }

    @Test
    void createRejectsArchivedProject() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ARCHIVED")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 10L, 2L, new CreateTaskRequest("Task", null, null, null, null)));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    void createRejectsAssigneeOutsideWorkspace() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(memberMapper.findActive(1L, 99L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 10L, 2L, new CreateTaskRequest("Task", null, null, 99L, null)));

        assertEquals(ErrorCode.VALIDATION_ERROR, ex.errorCode());
    }

    @Test
    void createPlacesTaskAtEndOfTodoColumn() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(taskMapper.maxPosition(1L, 10L, "TODO")).thenReturn(2048L);
        when(taskMapper.insert(any())).thenAnswer(invocation -> {
            TaskEntity entity = invocation.getArgument(0);
            entity.setId(100L);
            return 1;
        });
        when(taskMapper.findActive(1L, 100L)).thenReturn(Optional.of(task(100L, "TODO", 1L, 3072L)));

        TaskDto created = service.create(1L, 10L, 2L,
                new CreateTaskRequest("Task", null, TaskPriority.HIGH, null, null));

        assertEquals("TODO", created.status());
        assertEquals(3072L, created.position());
        verify(taskMapper).lockBoard("board:1:10:TODO");
    }

    @Test
    void updateMapsVersionMismatchTo409() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(taskMapper.findActive(1L, 100L)).thenReturn(Optional.of(task(100L, "TODO", 3L, 1024L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(taskMapper.updateFields(1L, 100L, 2L, "Changed", null, "HIGH", null, null)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.update(1L, 100L, 2L,
                        new UpdateTaskRequest("Changed", null, TaskPriority.HIGH, null, null, 2L)));

        assertEquals(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, ex.errorCode());
    }

    @Test
    void moveRejectsIllegalTransition() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(taskMapper.findActive(1L, 100L)).thenReturn(Optional.of(task(100L, "TODO", 1L, 1024L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.move(1L, 100L, 2L,
                        new MoveTaskRequest(TaskStatus.DONE, 1024L, 1L)));

        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, ex.errorCode());
        verify(taskMapper, never()).move(anyLong(), anyLong(), anyLong(), anyString(), anyLong());
    }

    @Test
    void moveWithinSameColumnReordersWithoutHistory() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(taskMapper.findActive(1L, 100L))
                .thenReturn(Optional.of(task(100L, "TODO", 1L, 2048L)))
                .thenReturn(Optional.of(task(100L, "TODO", 2L, 512L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        ColumnTask other = columnTask(101L, 1024L);
        when(taskMapper.findColumn(1L, 10L, "TODO", 100L)).thenReturn(List.of(other));
        when(taskMapper.move(1L, 100L, 1L, "TODO", 512L)).thenReturn(1);

        TaskDto moved = service.move(1L, 100L, 2L, new MoveTaskRequest(TaskStatus.TODO, 1L, 1L));

        assertEquals(512L, moved.position());
        verify(historyMapper, never()).insert(any());
        verify(auditService).record(eq(1L), eq(2L), eq("TASK_REORDERED"), eq("TASK"), eq(100L), anyMap());
    }

    @Test
    void moveAcrossColumnsWritesHistory() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, WorkspaceRole.MEMBER));
        when(taskMapper.findActive(1L, 100L))
                .thenReturn(Optional.of(task(100L, "TODO", 1L, 1024L)))
                .thenReturn(Optional.of(task(100L, "IN_PROGRESS", 2L, 1024L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(taskMapper.findColumn(1L, 10L, "IN_PROGRESS", 100L)).thenReturn(List.of());
        when(taskMapper.move(1L, 100L, 1L, "IN_PROGRESS", 1024L)).thenReturn(1);

        service.move(1L, 100L, 2L, new MoveTaskRequest(TaskStatus.IN_PROGRESS, 1L, 1L));

        verify(historyMapper).insert(any());
        verify(auditService).record(eq(1L), eq(2L), eq("TASK_STATUS_CHANGED"), eq("TASK"), eq(100L), anyMap());
    }

    @Test
    void viewerCannotCreateTask() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        assertThrows(BusinessException.class,
                () -> service.create(1L, 10L, 3L, new CreateTaskRequest("T", null, null, null, null)));
        verify(taskMapper, never()).insert(any());
    }

    @Test
    void deleteIsAllowedEvenWhenProjectIsArchived() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MANAGER)).thenReturn(member(2L, WorkspaceRole.MANAGER));
        when(taskMapper.findActive(1L, 100L)).thenReturn(Optional.of(task(100L, "TODO", 1L, 1024L)));

        service.delete(1L, 100L, 2L);

        verify(taskMapper).softDelete(1L, 100L);
    }

    private static ProjectEntity project(String status) {
        ProjectEntity entity = new ProjectEntity();
        entity.setId(10L);
        entity.setWorkspaceId(1L);
        entity.setStatus(status);
        return entity;
    }

    private static TaskEntity task(Long id, String status, Long version, Long position) {
        TaskEntity entity = new TaskEntity();
        entity.setId(id);
        entity.setWorkspaceId(1L);
        entity.setProjectId(10L);
        entity.setTitle("Task");
        entity.setStatus(status);
        entity.setPriority("MEDIUM");
        entity.setVersion(version);
        entity.setPosition(position);
        return entity;
    }

    private static ColumnTask columnTask(Long id, Long position) {
        ColumnTask column = new ColumnTask();
        column.setId(id);
        column.setPosition(position);
        return column;
    }

    private static WorkspaceMemberEntity member(Long userId, WorkspaceRole role) {
        WorkspaceMemberEntity entity = new WorkspaceMemberEntity();
        entity.setWorkspaceId(1L);
        entity.setUserId(userId);
        entity.setRole(role.name());
        return entity;
    }
}
