package com.teamflow.outbox;

import com.teamflow.common.json.JsonCodec;
import com.teamflow.notification.NotificationService;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.outbox.mapper.OutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxMapper outboxMapper;
    @Mock
    private NotificationService notificationService;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private PlatformTransactionManager transactionManager;

    private OutboxPublisher publisher;
    private final JsonCodec jsonCodec = new JsonCodec();

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        publisher = new OutboxPublisher(outboxMapper, notificationService, messagingTemplate, jsonCodec,
                transactionManager);
    }

    @Test
    void publishesEventCreatesNotificationAndMarksPublished() {
        OutboxEventEntity event = event();
        when(outboxMapper.claimBatch(any(), any(), anyInt())).thenReturn(List.of(event));

        publisher.publishPending();

        verify(notificationService).createFromEvent(eq(event), eq("TASK_STATUS_CHANGED"),
                eq(List.of(2L)), eq(1L), any(Map.class));
        verify(messagingTemplate).convertAndSendToUser(eq("2"), eq("/queue/notifications"), (Object) any());
        verify(messagingTemplate).convertAndSend(eq("/topic/workspaces/1/tasks"), (Object) any());
        verify(outboxMapper).markPublished(eq(7L), any(Instant.class));
        verify(outboxMapper, never()).markRetry(anyLong(), anyInt(), anyString(), any());
    }

    @Test
    void failedDispatchSchedulesRetry() {
        OutboxEventEntity event = event();
        when(outboxMapper.claimBatch(any(), any(), anyInt())).thenReturn(List.of(event));
        doThrow(new IllegalStateException("broker down"))
                .when(notificationService).createFromEvent(any(), any(), any(), any(), any());

        publisher.publishPending();

        ArgumentCaptor<Integer> retry = ArgumentCaptor.forClass(Integer.class);
        verify(outboxMapper).markRetry(eq(7L), retry.capture(), eq("PENDING"), any(Instant.class));
        assertEquals(1, retry.getValue());
        verify(outboxMapper, never()).markPublished(anyLong(), any());
    }

    private static OutboxEventEntity event() {
        OutboxEventEntity event = new OutboxEventEntity();
        event.setId(7L);
        event.setEventId(UUID.randomUUID());
        event.setWorkspaceId(1L);
        event.setEventType("TASK_STATUS_CHANGED");
        event.setAggregateId(100L);
        event.setRetryCount(0);
        event.setCreatedAt(Instant.now());
        event.setPayload("""
                {"resourceType":"TASK","actorId":1,"recipientIds":[2],"data":{"message":"m"}}
                """);
        return event;
    }
}
