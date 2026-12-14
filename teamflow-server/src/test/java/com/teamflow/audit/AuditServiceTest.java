package com.teamflow.audit;

import com.teamflow.audit.entity.AuditLogEntity;
import com.teamflow.audit.mapper.AuditLogMapper;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.json.JsonCodec;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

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
    void recordDropsSensitiveKeys() {
        service.record(1L, 2L, "TEST", "TASK", 3L,
                Map.of("title", "ok", "password", "secret", "accessToken", "abc"));

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogMapper).insert(captor.capture());
        String changes = captor.getValue().getChanges();
        assertTrue(changes.contains("ok"));
        assertFalse(changes.contains("secret"));
        assertFalse(changes.contains("abc"));
    }

    @Test
    void recordDropsSensitiveKeysInNestedObjects() {
        service.record(1L, 2L, "TEST", "TASK", 3L,
                Map.of("meta", Map.of("password", "nested-secret", "note", "ok")));

        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogMapper).insert(captor.capture());
        String changes = captor.getValue().getChanges();
        assertTrue(changes.contains("ok"));
        assertFalse(changes.contains("nested-secret"));
    }

    @Test
    void onlyAdminCanQueryAuditLogs() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.ADMIN))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        assertThrows(BusinessException.class, () -> service.list(1L, 3L, PageQuery.of(0, 20, null)));
        verify(auditLogMapper, never()).findPage(any(), any(Integer.class), any(Long.class));
    }

    @Test
    void adminQueryUsesWorkspaceScope() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.ADMIN)).thenReturn(null);
        when(auditLogMapper.count(1L)).thenReturn(0L);

        service.list(1L, 2L, PageQuery.of(0, 20, null));

        verify(auditLogMapper).count(1L);
        verify(auditLogMapper).findPage(1L, 20, 0L);
    }
}
