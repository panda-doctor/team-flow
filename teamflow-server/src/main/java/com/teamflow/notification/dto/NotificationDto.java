package com.teamflow.notification.dto;

import com.teamflow.notification.entity.NotificationEntity;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;

/** 通知视图：payload 解析为对象返回，前端不需要二次 JSON.parse。 */
public record NotificationDto(Long id, Long workspaceId, String type, Map<String, Object> payload,
                              Instant readAt, Instant createdAt) {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    public static NotificationDto from(NotificationEntity entity) {
        Map<String, Object> payload;
        try {
            payload = MAPPER.readValue(entity.getPayload(), Map.class);
        } catch (Exception ex) {
            payload = Map.of();
        }
        return new NotificationDto(entity.getId(), entity.getWorkspaceId(), entity.getType(), payload,
                entity.getReadAt(), entity.getCreatedAt());
    }
}
