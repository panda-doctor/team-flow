package com.teamflow.outbox;

import com.teamflow.common.json.JsonCodec;
import com.teamflow.outbox.entity.OutboxEventEntity;
import com.teamflow.outbox.mapper.OutboxMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 业务事件的写入入口：必须在业务事务内调用，保证业务数据与 Outbox 记录原子提交。
 */
@Service
public class OutboxService {

    private final OutboxMapper outboxMapper;
    private final JsonCodec jsonCodec;

    public OutboxService(OutboxMapper outboxMapper, JsonCodec jsonCodec) {
        this.outboxMapper = outboxMapper;
        this.jsonCodec = jsonCodec;
    }

    public UUID append(String eventType, Long workspaceId, String resourceType, Long resourceId,
                       Long actorId, List<Long> recipientIds, Map<String, Object> data) {
        UUID eventId = UUID.randomUUID();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resourceType", resourceType);
        payload.put("actorId", actorId);
        payload.put("recipientIds", recipientIds == null ? List.of() : recipientIds);
        payload.put("data", data == null ? Map.of() : data);

        OutboxEventEntity entity = new OutboxEventEntity();
        entity.setEventId(eventId);
        entity.setWorkspaceId(workspaceId);
        entity.setEventType(eventType);
        entity.setAggregateId(resourceId);
        entity.setPayload(jsonCodec.write(payload));
        entity.setStatus("PENDING");
        entity.setNextAttemptAt(Instant.now());
        outboxMapper.insert(entity);
        return eventId;
    }
}
