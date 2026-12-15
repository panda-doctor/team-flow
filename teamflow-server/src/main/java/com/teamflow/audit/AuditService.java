package com.teamflow.audit;

import com.teamflow.audit.dto.AuditLogDto;
import com.teamflow.audit.entity.AuditLogEntity;
import com.teamflow.audit.mapper.AuditLogMapper;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.json.JsonCodec;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.web.TraceIds;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.lang.reflect.Array;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 审计模块入口：关键写操作在同一事务内追加审计记录；
 * changes 按 action 采用字段白名单，并递归丢弃嵌套敏感 key、脱敏疑似凭证值、限制长度与集合规模。
 */
@Service
public class AuditService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_DEPTH = 5;
    private static final int MAX_COLLECTION_SIZE = 50;
    private static final int MAX_STRING_LENGTH = 500;
    private static final List<String> SENSITIVE_KEY_PARTS = List.of(
            "password", "passwd", "token", "secret", "cookie", "authorization",
            "apikey", "api_key", "credential", "sessionid", "session_id", "jwt", "csrf",
            "privatekey", "private_key");
    private static final Pattern SENSITIVE_VALUE_PATTERN = Pattern.compile(
            "(?is)^(?:bearer|basic)\\s+\\S+.*|^eyJ[A-Za-z0-9_-]*\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+.*"
                    + "|.*\\b(?:password|passwd|secret|token|api[_-]?key|authorization|cookie|jwt)\\s*[=:]\\s*\\S+.*");

    /** action 到可审计字段的白名单；未登记的 action 不会把任何 changes 写入数据库。 */
    private static final Map<String, Set<String>> ALLOWED_FIELDS = Map.ofEntries(
            Map.entry("DOCUMENT_CREATED", Set.of("title")),
            Map.entry("DOCUMENT_UPDATED", Set.of("title", "contentLength", "version")),
            Map.entry("DOCUMENT_DELETED", Set.of("title")),
            Map.entry("TASK_DOCUMENT_LINKED", Set.of("documentId")),
            Map.entry("TASK_DOCUMENT_UNLINKED", Set.of("documentId")),
            Map.entry("WORKSPACE_CREATED", Set.of("name")),
            Map.entry("WORKSPACE_UPDATED", Set.of("name", "description")),
            Map.entry("WORKSPACE_DELETED", Set.of("name")),
            Map.entry("OWNERSHIP_TRANSFERRED", Set.of("to")),
            Map.entry("TASK_CREATED", Set.of("title", "status")),
            Map.entry("TASK_UPDATED", Set.of("title", "description", "priority", "assigneeId", "dueDate")),
            Map.entry("TASK_DELETED", Set.of("title")),
            Map.entry("TASK_STATUS_CHANGED", Set.of("from", "to")),
            Map.entry("TASK_REORDERED", Set.of("position")),
            Map.entry("TASK_ASSIGNEE_CLEARED", Set.of("title", "assigneeId")),
            Map.entry("INVITATION_CREATED", Set.of("email", "role", "expiresAt")),
            Map.entry("INVITATION_REVOKED", Set.<String>of()),
            Map.entry("INVITATION_ACCEPTED", Set.of("role")),
            Map.entry("MEMBER_ROLE_CHANGED", Set.of("from", "to")),
            Map.entry("MEMBER_REMOVED", Set.of("role")),
            Map.entry("PROJECT_CREATED", Set.of("name")),
            Map.entry("PROJECT_UPDATED", Set.of("name", "status")),
            Map.entry("PROJECT_DELETED", Set.<String>of()));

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
        log.setChanges(jsonCodec.write(sanitize(action, changes)));
        log.setTraceId(TraceIds.current());
        auditLogMapper.insert(log);
    }

    public PageResponse<AuditLogDto> list(Long workspaceId, Long userId, PageQuery page) {
        access.requireAuditReader(workspaceId, userId);
        long total = auditLogMapper.count(workspaceId);
        List<AuditLogDto> items = auditLogMapper.findPage(workspaceId, page.size(), page.offset()).stream()
                .map(AuditLogDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    private Map<String, Object> sanitize(String action, Map<String, Object> changes) {
        if (changes == null) {
            return Map.of();
        }
        Set<String> allowed = ALLOWED_FIELDS.get(action);
        if (allowed == null) {
            LOGGER.warn("No audit field whitelist for action {}; dropping all changes", action);
            return Map.of();
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        changes.forEach((key, value) -> {
            if (allowed.contains(key) && isSafeKey(key)) {
                safe.put(key, sanitizeValue(value, 0));
            }
        });
        return safe;
    }

    /** 递归脱敏：嵌套 Map/Iterable/数组/POJO 同样处理，并限制深度、集合规模与字符串长度。 */
    private Object sanitizeValue(Object value, int depth) {
        if (value == null) {
            return null;
        }
        if (depth > MAX_DEPTH) {
            return "[TRUNCATED]";
        }
        if (value instanceof CharSequence text) {
            return sanitizeString(text.toString());
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Character) {
            return value;
        }
        if (value instanceof Enum<?> enumValue) {
            return enumValue.name();
        }
        if (value instanceof TemporalAccessor || value instanceof UUID) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> nested = new LinkedHashMap<>();
            map.forEach((key, nestedValue) -> {
                if (nested.size() >= MAX_COLLECTION_SIZE) {
                    return;
                }
                String nestedKey = key == null ? null : String.valueOf(key);
                if (isSafeKey(nestedKey)) {
                    nested.put(nestedKey, sanitizeValue(nestedValue, depth + 1));
                }
            });
            if (map.size() > MAX_COLLECTION_SIZE) {
                nested.put("_truncated", true);
            }
            return nested;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> items = new ArrayList<>();
            for (Object item : iterable) {
                if (items.size() >= MAX_COLLECTION_SIZE) {
                    items.add("[TRUNCATED]");
                    break;
                }
                items.add(sanitizeValue(item, depth + 1));
            }
            return items;
        }
        if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            List<Object> items = new ArrayList<>();
            for (int i = 0; i < Math.min(length, MAX_COLLECTION_SIZE); i++) {
                items.add(sanitizeValue(Array.get(value, i), depth + 1));
            }
            if (length > MAX_COLLECTION_SIZE) {
                items.add("[TRUNCATED]");
            }
            return items;
        }
        // 任意 POJO 先归一化为 Map/List/标量树，再递归脱敏，避免漏掉记录/包装对象中的敏感字段。
        Object normalized = jsonCodec.normalize(value);
        if (normalized == null || normalized == value) {
            return "[UNSERIALIZABLE]";
        }
        return sanitizeValue(normalized, depth + 1);
    }

    private static String sanitizeString(String value) {
        if (SENSITIVE_VALUE_PATTERN.matcher(value).matches()) {
            return "[REDACTED]";
        }
        if (value.length() > MAX_STRING_LENGTH) {
            return value.substring(0, MAX_STRING_LENGTH) + "...";
        }
        return value;
    }

    private static boolean isSafeKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        return SENSITIVE_KEY_PARTS.stream().noneMatch(lower::contains);
    }
}
