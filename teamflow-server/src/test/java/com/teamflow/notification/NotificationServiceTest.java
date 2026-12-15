package com.teamflow.notification;

import com.teamflow.common.json.JsonCodec;
import com.teamflow.comment.entity.CommentEntity;
import com.teamflow.comment.mapper.CommentMapper;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.notification.mapper.NotificationMapper;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationMapper notificationMapper;
    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private TaskMapper taskMapper;
    @Mock
    private CommentMapper commentMapper;

    private NotificationService service;
    private final JsonCodec jsonCodec = new JsonCodec();

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationMapper, jsonCodec, memberMapper, taskMapper, commentMapper);
    }

    @Test
    void skipsRecipientsWhoAreNoLongerWorkspaceMembers() {
        OutboxEventEntity event = event();
        activeComment();
        when(memberMapper.findActive(1L, 2L)).thenReturn(Optional.of(member(2L)));
        when(memberMapper.findActive(1L, 3L)).thenReturn(Optional.empty());
        when(notificationMapper.insertIgnore(eq(1L), eq(2L), eq(event.getEventId()),
                eq("COMMENT_ADDED"), anyString())).thenReturn(1);

        List<Long> notified = service.createFromEvent(event, "COMMENT_ADDED", List.of(2L, 3L),
                1L, Map.of("message", "hello", "taskId", 10L));

        assertEquals(List.of(2L), notified);
        verify(notificationMapper).insertIgnore(eq(1L), eq(2L), eq(event.getEventId()),
                eq("COMMENT_ADDED"), anyString());
        verify(notificationMapper, never()).insertIgnore(eq(1L), eq(3L), any(), anyString(), anyString());
        verify(notificationMapper, never()).insertIgnore(eq(1L), eq(1L), any(), anyString(), anyString());
    }

    @Test
    void doesNothingWithoutRecipients() {
        List<Long> notified = service.createFromEvent(event(), "COMMENT_ADDED", List.of(), 1L, Map.of());

        assertEquals(List.of(), notified);
        verify(notificationMapper, never()).insertIgnore(any(), any(), any(), anyString(), anyString());
    }

    @Test
    void doesNotReturnRecipientWhoseNotificationAlreadyExists() {
        OutboxEventEntity event = event();
        activeComment();
        when(memberMapper.findActive(1L, 2L)).thenReturn(Optional.of(member(2L)));
        when(notificationMapper.insertIgnore(eq(1L), eq(2L), eq(event.getEventId()),
                eq("COMMENT_ADDED"), anyString())).thenReturn(0);

        List<Long> notified = service.createFromEvent(event, "COMMENT_ADDED", List.of(2L),
                1L, Map.of("message", "hello", "taskId", 10L));

        assertEquals(List.of(), notified);
    }

    @Test
    void skipsNotificationWhenTaskWasDeleted() {
        OutboxEventEntity event = event();
        event.setEventType("TASK_STATUS_CHANGED");
        event.setAggregateId(100L);
        when(taskMapper.findActive(1L, 100L)).thenReturn(Optional.empty());

        List<Long> notified = service.createFromEvent(event, "TASK_STATUS_CHANGED", List.of(2L),
                1L, Map.of("message", "deleted task"));

        assertEquals(List.of(), notified);
        verify(memberMapper, never()).findActive(any(), any());
        verify(notificationMapper, never()).insertIgnore(any(), any(), any(), anyString(), anyString());
    }

    @Test
    void skipsCommentNotificationWhenCommentWasDeleted() {
        OutboxEventEntity event = event();
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task()));
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.empty());

        List<Long> notified = service.createFromEvent(event, "COMMENT_ADDED", List.of(2L),
                1L, Map.of("message", "deleted comment", "taskId", 10L));

        assertEquals(List.of(), notified);
        verify(memberMapper, never()).findActive(any(), any());
        verify(notificationMapper, never()).insertIgnore(any(), any(), any(), anyString(), anyString());
    }

    private static OutboxEventEntity event() {
        OutboxEventEntity event = new OutboxEventEntity();
        event.setId(7L);
        event.setEventId(UUID.randomUUID());
        event.setWorkspaceId(1L);
        event.setEventType("COMMENT_ADDED");
        event.setAggregateId(50L);
        event.setCreatedAt(Instant.now());
        return event;
    }

    private void activeComment() {
        when(taskMapper.findActive(1L, 10L)).thenReturn(Optional.of(task()));
        CommentEntity comment = new CommentEntity();
        comment.setId(50L);
        when(commentMapper.findActive(1L, 10L, 50L)).thenReturn(Optional.of(comment));
    }

    private static TaskEntity task() {
        TaskEntity task = new TaskEntity();
        task.setId(10L);
        return task;
    }

    private static WorkspaceMemberEntity member(Long userId) {
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(1L);
        member.setUserId(userId);
        member.setRole("MEMBER");
        return member;
    }
}
