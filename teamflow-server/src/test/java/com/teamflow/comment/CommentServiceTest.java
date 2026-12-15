package com.teamflow.comment;

import com.teamflow.comment.dto.CommentDto;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.comment.entity.CommentEntity;
import com.teamflow.comment.mapper.CommentMapper;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.outbox.OutboxService;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentMapper commentMapper;
    @Mock
    private TaskMapper taskMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private OutboxService outboxService;
    @Mock
    private ProjectMapper projectMapper;

    private CommentService service;

    @BeforeEach
    void setUp() {
        service = new CommentService(commentMapper, taskMapper, access, outboxService, projectMapper);
    }

    @Test
    void createNotifiesAssigneeAndCreatorExceptAuthor() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(3L, 2L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(commentMapper.insert(any())).thenAnswer(invocation -> {
            CommentEntity entity = invocation.getArgument(0);
            entity.setId(50L);
            entity.setCreatedAt(Instant.now());
            return 1;
        });
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment(50L, 3L, null)));

        service.create(1L, 10L, 3L, new CreateCommentRequest("hello"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Long>> recipients = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outboxService).append(eq("COMMENT_ADDED"), eq(1L), eq("COMMENT"), eq(50L), eq(3L),
                recipients.capture(), data.capture());
        assertEquals(List.of(2L), recipients.getValue());
        assertFalse(data.getValue().containsKey("excerpt"));
        assertEquals("在任务「Task」中发表了评论", data.getValue().get("message"));
    }

    @Test
    void viewerCannotCreateComment() {
        when(access.requireAtLeast(1L, 4L, WorkspaceRole.MEMBER))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        assertThrows(BusinessException.class,
                () -> service.create(1L, 10L, 4L, new CreateCommentRequest("x")));
        verify(commentMapper, never()).insert(any());
    }

    @Test
    void cannotCommentOnArchivedProject() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ARCHIVED")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(1L, 10L, 3L, new CreateCommentRequest("x")));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(commentMapper, never()).insert(any());
    }

    @Test
    void nonAuthorMemberCannotDeleteComment() {
        when(access.requireAtLeast(1L, 5L, WorkspaceRole.MEMBER)).thenReturn(member(5L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment(50L, 3L, null)));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(1L, 10L, 5L, 50L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
        verify(commentMapper, never()).softDelete(anyLong(), anyLong());
    }

    @Test
    void viewerAuthorCannotDeleteComment() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(1L, 10L, 3L, 50L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
        verify(commentMapper, never()).softDelete(anyLong(), anyLong());
    }

    @Test
    void authorCanDeleteOwnComment() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment(50L, 3L, null)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(commentMapper.softDelete(1L, 50L)).thenReturn(1);

        service.delete(1L, 10L, 3L, 50L);

        verify(commentMapper).softDelete(1L, 50L);
        verify(outboxService).append(eq("COMMENT_DELETED"), eq(1L), eq("COMMENT"), eq(50L), eq(3L),
                anyList(), anyMap());
    }

    @Test
    void deleteReturns404WhenConcurrentDeleteAlreadyWon() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment(50L, 3L, null)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ACTIVE")));
        when(commentMapper.softDelete(1L, 50L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.delete(1L, 10L, 3L, 50L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
        verifyNoInteractions(outboxService);
    }

    @Test
    void cannotDeleteCommentOnArchivedProject() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment(50L, 3L, null)));
        when(projectMapper.findActive(1L, 10L)).thenReturn(Optional.of(project("ARCHIVED")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.delete(1L, 10L, 3L, 50L));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
        verify(commentMapper, never()).softDelete(anyLong(), anyLong());
        verifyNoInteractions(outboxService);
    }

    @Test
    void deletedCommentIsReturnedAsPlaceholder() {
        when(access.requireMember(1L, 3L)).thenReturn(member(3L, "MEMBER"));
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task(2L, 2L)));
        when(commentMapper.count(1L, 10L)).thenReturn(1L);
        CommentEntity deleted = comment(50L, 3L, Instant.now());
        when(commentMapper.findPage(1L, 10L, 20, 0L)).thenReturn(List.of(deleted));

        CommentDto dto = service.list(1L, 10L, 3L, PageQuery.of(0, 20, null)).items().getFirst();

        assertTrue(dto.deleted());
        assertEquals("该评论已删除", dto.content());
    }

    private static TaskEntity task(Long createdBy, Long assigneeId) {
        TaskEntity task = new TaskEntity();
        task.setId(10L);
        task.setWorkspaceId(1L);
        task.setProjectId(10L);
        task.setCreatedBy(createdBy);
        task.setAssigneeId(assigneeId);
        task.setTitle("Task");
        task.setStatus("TODO");
        return task;
    }

    private static CommentEntity comment(Long id, Long authorId, Instant deletedAt) {
        CommentEntity comment = new CommentEntity();
        comment.setId(id);
        comment.setWorkspaceId(1L);
        comment.setTaskId(10L);
        comment.setAuthorId(authorId);
        comment.setContent("hello");
        comment.setDeletedAt(deletedAt);
        comment.setCreatedAt(Instant.now());
        return comment;
    }

    private static WorkspaceMemberEntity member(Long userId, String role) {
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(1L);
        member.setUserId(userId);
        member.setRole(role);
        return member;
    }

    private static ProjectEntity project(String status) {
        ProjectEntity project = new ProjectEntity();
        project.setId(10L);
        project.setWorkspaceId(1L);
        project.setStatus(status);
        return project;
    }
}
