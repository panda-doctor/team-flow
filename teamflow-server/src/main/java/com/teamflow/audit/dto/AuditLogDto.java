package com.teamflow.audit.dto;

import com.teamflow.audit.entity.AuditLogEntity;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;

/** 审计日志视图：changes 解析为对象返回。 */
public record AuditLogDto(Long id, Long actorId, String action, String resourceType, Long resourceId,
                          Map<String, Object> changes, String traceId, Instant createdAt) {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    @SuppressWarnings("unchecked")
    public static AuditLogDto from(AuditLogEntity entity) {
        Map<String, Object> changes;
        try {
            changes = MAPPER.readValue(entity.getChanges(), Map.class);
        } catch (Exception ex) {
            changes = Map.of();
        }
        return new AuditLogDto(entity.getId(), entity.getActorId(), entity.getAction(),
                entity.getResourceType(), entity.getResourceId(), changes, entity.getTraceId(),
                entity.getCreatedAt());
    }
}
