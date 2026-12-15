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
import java.util.UUID;

/**
 * Outbox 投递器：短事务领取事件、事务内持久化通知并 CAS 标记发布，提交后才推送 STOMP；
 * 失败按指数退避重试，超过上限转 DEAD。重复投递由通知唯一约束兜底。
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int MAX_RETRY = 5;
    private static final int BATCH_SIZE = 20;
    private static final int MAX_ERROR_LENGTH = 500;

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
        UUID leaseToken = UUID.randomUUID();
        // 领取使用独立短事务提交，事件处理与失败标记各自独立事务，数据库异常也能正确累计重试
        List<OutboxEventEntity> events = transactionTemplate.execute(status ->
                outboxMapper.claimBatch(now, now.plusSeconds(30), BATCH_SIZE, leaseToken));
        if (events == null || events.isEmpty()) {
            return;
        }
        for (OutboxEventEntity event : events) {
            try {
                RealtimeDispatch dispatch = transactionTemplate.execute(status -> {
                    RealtimeDispatch result = dispatch(event);
                    if (outboxMapper.markPublished(event.getId(), Instant.now(), event.getLeaseToken()) != 1) {
                        throw new LeaseLostException(event.getId());
                    }
                    return result;
                });
                if (dispatch != null) {
                    emit(dispatch);
                }
            } catch (LeaseLostException ex) {
                log.warn("Outbox lease lost for event {}; another worker may own delivery", event.getEventId());
            } catch (RuntimeException ex) {
                log.warn("Outbox dispatch failed for event {}: {}", event.getEventId(), ex.getMessage());
                try {
                    transactionTemplate.executeWithoutResult(status -> scheduleRetry(event, ex));
                } catch (RuntimeException retryFailure) {
                    log.error("Failed to persist retry for event {}", event.getEventId(), retryFailure);
                }
            }
        }
    }

    private RealtimeDispatch dispatch(OutboxEventEntity event) {
        Map<String, Object> payload = jsonCodec.readMap(event.getPayload());
        Map<String, Object> data = asMap(payload.get("data"));
        List<Long> recipients = asLongList(payload.get("recipientIds"));
        String resourceType = String.valueOf(payload.getOrDefault("resourceType", "TASK"));
        Long actorId = payload.get("actorId") instanceof Number number ? number.longValue() : null;

        String notificationType = notificationTypeOf(event.getEventType());
        List<Long> notifiedRecipients = List.of();
        if (notificationType != null) {
            notifiedRecipients = notificationService.createFromEvent(
                    event, notificationType, recipients, actorId, data);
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
            // 成员/邀请事件只生成个人通知，不应广播到任务主题
            case "MEMBER", "INVITATION" -> null;
            default -> "/topic/workspaces/" + event.getWorkspaceId() + "/tasks";
        };
        return new RealtimeDispatch(event, topic, message, notifiedRecipients, actorId, notificationType, data);
    }

    /** STOMP 是提交后尽力投递；失败不回滚数据库通知，前端可通过 REST 恢复事实数据。 */
    private void emit(RealtimeDispatch dispatch) {
        if (dispatch.notificationType() != null) {
            try {
                pushNotifications(dispatch.notifiedRecipients(), dispatch.actorId(), dispatch.notificationType(),
                        dispatch.event(), dispatch.data());
            } catch (RuntimeException ex) {
                log.warn("Outbox user notification publish failed for event {}: {}",
                        dispatch.event().getEventId(), ex.getMessage());
            }
        }
        if (dispatch.topic() != null) {
            try {
                messagingTemplate.convertAndSend(dispatch.topic(), (Object) dispatch.message());
            } catch (RuntimeException ex) {
                log.warn("Outbox topic publish failed for event {}: {}",
                        dispatch.event().getEventId(), ex.getMessage());
            }
        }
    }

    private void scheduleRetry(OutboxEventEntity event, RuntimeException cause) {
        int retry = (event.getRetryCount() == null ? 0 : event.getRetryCount()) + 1;
        boolean dead = retry >= MAX_RETRY;
        long backoffSeconds = Math.min(300L, 5L * (1L << Math.min(retry, 6)));
        int updated = outboxMapper.markRetry(event.getId(), retry, dead ? "DEAD" : "PENDING",
                Instant.now().plusSeconds(backoffSeconds), event.getLeaseToken(), describe(cause));
        if (updated != 1) {
            log.warn("Outbox lease lost while scheduling retry for event {}", event.getEventId());
        }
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
            case "INVITATION_ACCEPTED" -> "INVITATION_ACCEPTED";
            case "MEMBER_ROLE_CHANGED" -> "MEMBER_ROLE_CHANGED";
            default -> null;
        };
    }

    private static String describe(RuntimeException exception) {
        String message = exception.getMessage();
        String text = exception.getClass().getSimpleName() + (message == null ? "" : ": " + message);
        return text.length() <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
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

    private record RealtimeDispatch(OutboxEventEntity event, String topic, Map<String, Object> message,
                                    List<Long> notifiedRecipients, Long actorId,
                                    String notificationType, Map<String, Object> data) {
    }

    private static final class LeaseLostException extends RuntimeException {
        private LeaseLostException(Long eventId) {
            super("outbox lease lost for row " + eventId);
        }
    }
}
