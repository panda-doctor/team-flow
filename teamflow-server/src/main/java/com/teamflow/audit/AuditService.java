package com.teamflow.audit;

import com.teamflow.audit.dto.AuditLogDto;
import com.teamflow.audit.entity.AuditLogEntity;
import com.teamflow.audit.mapper.AuditLogMapper;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.json.JsonCodec;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.web.TraceIds;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 审计模块入口：关键写操作在同一事务内追加审计记录；
 * changes 只允许白名单字段，禁止写入密码、Token、Cookie 等敏感值。
 */
@Service
public class AuditService {

    private static final Set<String> FORBIDDEN_KEYS = Set.of(
            "password", "token", "accessToken", "refreshToken", "cookie", "secret", "authorization");

    private final AuditLogMapper auditLogMapper;
    private final WorkspaceAccess access;
    private final JsonCodec jsonCodec;

    public AuditService(AuditLogMapper auditLogMapper, WorkspaceAccess access, JsonCodec jsonCodec) {
        this.auditLogMapper = auditLogMapper;
        this.access = access;
        this.jsonCodec = jsonCodec;
    }

    public void record(Long workspaceId, Long actorId, String action, String resourceType,
                       Long resourceId, Map<String, Object> changes) {
        AuditLogEntity log = new AuditLogEntity();
        log.setWorkspaceId(workspaceId);
        log.setActorId(actorId);
        log.setAction(action);
        log.setResourceType(resourceType);
        log.setResourceId(resourceId);
        log.setChanges(jsonCodec.write(sanitize(changes)));
        log.setTraceId(TraceIds.current());
        auditLogMapper.insert(log);
    }

    public PageResponse<AuditLogDto> list(Long workspaceId, Long userId, PageQuery page) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.ADMIN);
        long total = auditLogMapper.count(workspaceId);
        List<AuditLogDto> items = auditLogMapper.findPage(workspaceId, page.size(), page.offset()).stream()
                .map(AuditLogDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    private static Map<String, Object> sanitize(Map<String, Object> changes) {
        if (changes == null) {
            return Map.of();
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        changes.forEach((key, value) -> {
            if (isSafeKey(key)) {
                safe.put(key, sanitizeValue(value));
            }
        });
        return safe;
    }

    /** 递归脱敏：嵌套对象与列表中的敏感 key 同样丢弃。 */
    private static Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> nested = new LinkedHashMap<>();
            map.forEach((key, nestedValue) -> {
                String nestedKey = key == null ? null : String.valueOf(key);
                if (isSafeKey(nestedKey)) {
                    nested.put(nestedKey, sanitizeValue(nestedValue));
                }
            });
            return nested;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(AuditService::sanitizeValue).toList();
        }
        return value;
    }

    private static boolean isSafeKey(String key) {
        return key != null && FORBIDDEN_KEYS.stream().noneMatch(forbidden ->
                key.toLowerCase().contains(forbidden.toLowerCase()));
    }
}
