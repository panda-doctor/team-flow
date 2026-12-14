package com.teamflow.outbox;

import com.teamflow.common.json.JsonCodec;
import com.teamflow.notification.NotificationService;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.outbox.mapper.OutboxMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Outbox 投递器：短事务领取事件，生成通知并推送 STOMP；
 * 失败按指数退避重试，超过上限转 DEAD。重复投递由通知唯一约束兜底。
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int MAX_RETRY = 5;
    private static final int BATCH_SIZE = 20;

    private final OutboxMapper outboxMapper;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;
    private final JsonCodec jsonCodec;
    private final TransactionTemplate transactionTemplate;

    public OutboxPublisher(OutboxMapper outboxMapper, NotificationService notificationService,
                           SimpMessagingTemplate messagingTemplate, JsonCodec jsonCodec,
                           PlatformTransactionManager transactionManager) {
        this.outboxMapper = outboxMapper;
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
        this.jsonCodec = jsonCodec;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        Instant now = Instant.now();
        // 领取使用独立短事务提交，事件处理与失败标记各自独立事务，数据库异常也能正确累计重试
        List<OutboxEventEntity> events = transactionTemplate.execute(status ->
                outboxMapper.claimBatch(now, now.plusSeconds(30), BATCH_SIZE));
        if (events == null || events.isEmpty()) {
            return;
        }
        for (OutboxEventEntity event : events) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    dispatch(event);
                    outboxMapper.markPublished(event.getId(), Instant.now());
                });
            } catch (RuntimeException ex) {
                log.warn("Outbox dispatch failed for event {}: {}", event.getEventId(), ex.getMessage());
                try {
                    transactionTemplate.executeWithoutResult(status -> scheduleRetry(event));
                } catch (RuntimeException retryFailure) {
                    log.error("Failed to persist retry for event {}", event.getEventId(), retryFailure);
                }
            }
        }
    }

    private void dispatch(OutboxEventEntity event) {
        Map<String, Object> payload = jsonCodec.readMap(event.getPayload());
        Map<String, Object> data = asMap(payload.get("data"));
        List<Long> recipients = asLongList(payload.get("recipientIds"));
        String resourceType = String.valueOf(payload.getOrDefault("resourceType", "TASK"));
        Long actorId = payload.get("actorId") instanceof Number number ? number.longValue() : null;

        String notificationType = notificationTypeOf(event.getEventType());
        if (notificationType != null) {
            notificationService.createFromEvent(event, notificationType, recipients, actorId, data);
            pushNotifications(recipients, actorId, notificationType, event, data);
        }

        Map<String, Object> message = Map.of(
                "eventId", event.getEventId().toString(),
                "type", event.getEventType(),
                "workspaceId", event.getWorkspaceId(),
                "resourceType", resourceType,
                "resourceId", event.getAggregateId(),
                "actorId", actorId == null ? 0 : actorId,
                "occurredAt", event.getCreatedAt() == null ? Instant.now().toString() : event.getCreatedAt().toString(),
                "payload", data);
        String topic = switch (resourceType) {
            case "COMMENT" -> "/topic/workspaces/" + event.getWorkspaceId() + "/comments";
            case "DOCUMENT" -> "/topic/workspaces/" + event.getWorkspaceId() + "/documents";
            default -> "/topic/workspaces/" + event.getWorkspaceId() + "/tasks";
        };
        messagingTemplate.convertAndSend(topic, (Object) message);
    }

    private void scheduleRetry(OutboxEventEntity event) {
        int retry = (event.getRetryCount() == null ? 0 : event.getRetryCount()) + 1;
        boolean dead = retry >= MAX_RETRY;
        long backoffSeconds = Math.min(300L, 5L * (1L << Math.min(retry, 6)));
        outboxMapper.markRetry(event.getId(), retry, dead ? "DEAD" : "PENDING",
                Instant.now().plusSeconds(backoffSeconds));
    }

    /** 个人通知同时推送 /user/queue/notifications，前端只据此刷新未读数。 */
    private void pushNotifications(List<Long> recipients, Long actorId, String notificationType,
                                   OutboxEventEntity event, Map<String, Object> data) {
        Map<String, Object> payload = Map.of(
                "type", notificationType,
                "resourceId", event.getAggregateId(),
                "payload", data);
        for (Long recipient : recipients) {
            if (recipient != null && !recipient.equals(actorId)) {
                messagingTemplate.convertAndSendToUser(String.valueOf(recipient),
                        "/queue/notifications", (Object) payload);
            }
        }
    }

    /** 通知类型受 notifications.ck_notification_type 约束，其余事件只推送 topic。 */
    private static String notificationTypeOf(String eventType) {
        return switch (eventType) {
            case "COMMENT_ADDED" -> "COMMENT_ADDED";
            case "TASK_STATUS_CHANGED" -> "TASK_STATUS_CHANGED";
            case "TASK_CREATED", "TASK_UPDATED" -> "TASK_ASSIGNED";
            default -> null;
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static List<Long> asLongList(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream()
                .filter(Number.class::isInstance)
                .map(item -> ((Number) item).longValue())
                .toList();
    }
}
