package com.teamflow.audit;

import com.teamflow.audit.entity.AuditLogEntity;
import com.teamflow.audit.mapper.AuditLogMapper;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.json.JsonCodec;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogMapper auditLogMapper;
    @Mock
    private WorkspaceAccess access;

    private AuditService service;
    private final JsonCodec jsonCodec = new JsonCodec();

    @BeforeEach
    void setUp() {
        service = new AuditService(auditLogMapper, access, jsonCodec);
    }

    @Test
    void recordKeepsOnlyFieldsAllowedForAction() {
        service.record(1L, 2L, "TASK_CREATED", "TASK", 3L, Map.of(
                "title", "keep-title",
                "status", "TODO",
                "password", "secret-password",
                "accessToken", "secret-access-token",
                "unexpected", "not-whitelisted"));

        Map<String, Object> parsed = jsonCodec.readMap(lastChanges());
        assertEquals(Set.of("title", "status"), parsed.keySet());
        assertEquals("keep-title", parsed.get("title"));
        assertEquals("TODO", parsed.get("status"));
    }

    @Test
    void recordDropsSensitiveKeysInNestedMapsIterablesArraysAndPojos() {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("password", "nested-password-hidden");
        nested.put("apiKey", "nested-api-key-hidden");
        nested.put("credential", "nested-credential-hidden");
        nested.put("jwt", "nested-jwt-hidden");
        nested.put("sessionId", "nested-session-hidden");
        nested.put("note", "keep-nested-note");
        nested.put("list", List.of(Map.of("token", "list-token-hidden", "note", "keep-list-note")));
        nested.put("set", Set.of(Map.of("apiKey", "set-api-key-hidden", "note", "keep-set-note")));
        nested.put("array", new Object[]{"keep-array", "Bearer array-token-hidden",
                Map.of("sessionId", "array-session-hidden", "note", "keep-array-map")});
        nested.put("pojo", new SampleRecord("keep-pojo", "pojo-token-hidden", "Bearer pojo-token-hidden"));

        service.record(1L, 2L, "TASK_UPDATED", "TASK", 3L, Map.of("description", nested));

        String changes = lastChanges();
        assertTrue(changes.contains("keep-nested-note"));
        assertTrue(changes.contains("keep-list-note"));
        assertTrue(changes.contains("keep-set-note"));
        assertTrue(changes.contains("keep-array"));
        assertTrue(changes.contains("keep-array-map"));
        assertTrue(changes.contains("keep-pojo"));
        assertFalse(changes.contains("hidden"));
    }

    @Test
    void recordRedactsSecretLookingValuesAndTruncatesLongStrings() {
        String longText = "x".repeat(600);
        service.record(1L, 2L, "TASK_CREATED", "TASK", 3L, Map.of(
                "title", "Bearer secret-token-value",
                "status", longText));

        Map<String, Object> parsed = jsonCodec.readMap(lastChanges());
        assertEquals("[REDACTED]", parsed.get("title"));
        String status = (String) parsed.get("status");
        assertTrue(status.endsWith("..."));
        assertTrue(status.length() < longText.length());
    }

    @Test
    void unknownActionDropsAllChanges() {
        service.record(1L, 2L, "NOT_REGISTERED", "TASK", 3L, Map.of("title", "drop-me"));

        assertEquals("{}", lastChanges());
    }

    @Test
    void onlyAdminCanQueryAuditLogs() {
        org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"))
                .when(access).requireAuditReader(1L, 3L);

        assertThrows(BusinessException.class, () -> service.list(1L, 3L, PageQuery.of(0, 20, null)));
        verify(auditLogMapper, never()).findPage(any(), any(Integer.class), any(Long.class));
    }

    @Test
    void deletedWorkspaceOwnerCanQueryAudit() {
        when(auditLogMapper.count(1L)).thenReturn(0L);

        service.list(1L, 2L, PageQuery.of(0, 20, null));

        verify(auditLogMapper).count(1L);
    }

    @Test
    void adminQueryUsesWorkspaceScope() {
        when(auditLogMapper.count(1L)).thenReturn(0L);

        service.list(1L, 2L, PageQuery.of(0, 20, null));

        verify(auditLogMapper).count(1L);
        verify(auditLogMapper).findPage(1L, 20, 0L);
    }

    private String lastChanges() {
        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogMapper).insert(captor.capture());
        return captor.getValue().getChanges();
    }

    private record SampleRecord(String label, String token, String note) {
    }
}
