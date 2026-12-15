package com.teamflow.notification;

import com.teamflow.common.api.PageResponse;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.json.JsonCodec;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.comment.api.CommentModuleApi;
import com.teamflow.member.api.MemberModuleApi;
import com.teamflow.notification.dto.NotificationDto;
import com.teamflow.notification.entity.NotificationEntity;
import com.teamflow.notification.mapper.NotificationMapper;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.task.api.TaskModuleApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 通知模块入口：按 Outbox 事件生成通知（事件级幂等），
 * 查询与已读操作始终绑定当前用户，避免越权读取他人通知。
 */
@Service
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final JsonCodec jsonCodec;
    private final MemberModuleApi memberApi;
    private final TaskModuleApi taskApi;
    private final CommentModuleApi commentApi;

    public NotificationService(NotificationMapper notificationMapper, JsonCodec jsonCodec,
                               MemberModuleApi memberApi, TaskModuleApi taskApi,
                               CommentModuleApi commentApi) {
        this.notificationMapper = notificationMapper;
        this.jsonCodec = jsonCodec;
        this.memberApi = memberApi;
        this.taskApi = taskApi;
        this.commentApi = commentApi;
    }

    /** 同一事件对同一用户只会生成一条通知（唯一约束 + ON CONFLICT DO NOTHING）。 */
    @Transactional
    public List<Long> createFromEvent(OutboxEventEntity event, String notificationType, List<Long> recipients,
                                      Long actorId, Map<String, Object> data) {
        if (recipients == null || recipients.isEmpty()) {
            return List.of();
        }
        if (!resourceIsActive(event, notificationType, data)) {
            return List.of();
        }
        Map<String, Object> payload = new LinkedHashMap<>(data);
        payload.put("eventType", event.getEventType());
        payload.put("resourceId", event.getAggregateId());
        String payloadJson = jsonCodec.write(payload);
        List<Long> notifiedRecipients = new ArrayList<>();
        for (Long recipient : new LinkedHashSet<>(recipients)) {
            if (recipient == null || recipient.equals(actorId)) {
                continue;
            }
            // 事件里的接收者是写入时快照；投递时再次校验成员身份，避免移除后继续收到通知
            if (memberApi.findActive(event.getWorkspaceId(), recipient).isEmpty()) {
                continue;
            }
            int inserted = notificationMapper.insertIgnore(event.getWorkspaceId(), recipient, event.getEventId(),
                    notificationType, payloadJson);
            if (inserted > 0) {
                notifiedRecipients.add(recipient);
            }
        }
        return notifiedRecipients;
    }

    /** 投递时复核目标资源可见性，避免任务/评论删除后仍生成指向已删资源的通知。 */
    private boolean resourceIsActive(OutboxEventEntity event, String notificationType, Map<String, Object> data) {
        if (notificationType.startsWith("TASK_")) {
            return taskApi.findActive(event.getWorkspaceId(), event.getAggregateId()).isPresent();
        }
        if ("COMMENT_ADDED".equals(notificationType)) {
            Long taskId = asLong(data.get("taskId"));
            if (taskId == null
                    || taskApi.findActive(event.getWorkspaceId(), taskId).isEmpty()) {
                return false;
            }
            return commentApi.isActive(event.getWorkspaceId(), taskId, event.getAggregateId());
        }
        return true;
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    public PageResponse<NotificationDto> list(Long userId, PageQuery page) {
        long total = notificationMapper.count(userId);
        List<NotificationDto> items = notificationMapper.findPage(userId, page.size(), page.offset()).stream()
                .map(NotificationDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    public long unreadCount(Long userId) {
        return notificationMapper.countUnread(userId);
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        int rows = notificationMapper.markRead(notificationId, userId, Instant.now());
        if (rows == 0 && notificationMapper.countByIdAndUser(notificationId, userId) == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "通知不存在");
        }
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationMapper.markAllRead(userId, Instant.now());
    }
}
