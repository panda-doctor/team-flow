package com.teamflow.notification;

import com.teamflow.common.json.JsonCodec;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.notification.mapper.NotificationMapper;
import com.teamflow.outbox.entity.OutboxEventEntity;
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

    private NotificationService service;
    private final JsonCodec jsonCodec = new JsonCodec();

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationMapper, jsonCodec, memberMapper);
    }

    @Test
    void skipsRecipientsWhoAreNoLongerWorkspaceMembers() {
        OutboxEventEntity event = event();
        when(memberMapper.findActive(1L, 2L)).thenReturn(Optional.of(member(2L)));
        when(memberMapper.findActive(1L, 3L)).thenReturn(Optional.empty());

        service.createFromEvent(event, "COMMENT_ADDED", List.of(2L, 3L), 1L, Map.of("message", "hello"));

        verify(notificationMapper).insertIgnore(eq(1L), eq(2L), eq(event.getEventId()),
                eq("COMMENT_ADDED"), anyString());
        verify(notificationMapper, never()).insertIgnore(eq(1L), eq(3L), any(), anyString(), anyString());
        verify(notificationMapper, never()).insertIgnore(eq(1L), eq(1L), any(), anyString(), anyString());
    }

    @Test
    void doesNothingWithoutRecipients() {
        service.createFromEvent(event(), "COMMENT_ADDED", List.of(), 1L, Map.of());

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

    private static WorkspaceMemberEntity member(Long userId) {
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(1L);
        member.setUserId(userId);
        member.setRole("MEMBER");
        return member;
    }
}
