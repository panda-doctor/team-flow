package com.teamflow.document;

import com.teamflow.audit.AuditService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.document.dto.CreateDocumentRequest;
import com.teamflow.document.dto.UpdateDocumentRequest;
import com.teamflow.document.entity.DocumentEntity;
import com.teamflow.document.mapper.DocumentMapper;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.outbox.OutboxService;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private DocumentMapper documentMapper;
    @Mock
    private TaskMapper taskMapper;
    @Mock
    private WorkspaceAccess access;
    @Mock
    private AuditService auditService;
    @Mock
    private OutboxService outboxService;

    private DocumentService service;

    @BeforeEach
    void setUp() {
        service = new DocumentService(documentMapper, taskMapper, access, auditService, outboxService);
    }

    @Test
    void createTrimsTitleAndWritesAuditAndOutbox() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, "MEMBER"));
        when(documentMapper.insert(any())).thenAnswer(invocation -> {
            DocumentEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return 1;
        });
        when(documentMapper.findActive(1L, 10L)).thenReturn(Optional.of(document(10L, 2L)));

        service.create(1L, 2L, new CreateDocumentRequest("  Guide  ", "# hi"));

        ArgumentCaptor<DocumentEntity> captor = ArgumentCaptor.forClass(DocumentEntity.class);
        verify(documentMapper).insert(captor.capture());
        assertEquals("Guide", captor.getValue().getTitle());
        verify(auditService).record(eq(1L), eq(2L), eq("DOCUMENT_CREATED"), eq("DOCUMENT"), eq(10L), anyMap());
        verify(outboxService).append(eq("DOCUMENT_CREATED"), eq(1L), eq("DOCUMENT"), eq(10L), eq(2L),
                any(), anyMap());
    }

    @Test
    void viewerCannotCreateDocument() {
        when(access.requireAtLeast(1L, 3L, WorkspaceRole.MEMBER))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "当前角色无法执行该操作"));

        assertThrows(BusinessException.class,
                () -> service.create(1L, 3L, new CreateDocumentRequest("x", null)));
        verify(documentMapper, never()).insert(any());
    }

    @Test
    void nonAuthorMemberCannotDeleteDocument() {
        when(access.requireMember(1L, 5L)).thenReturn(member(5L, "MEMBER"));
        when(documentMapper.findActive(1L, 10L)).thenReturn(Optional.of(document(10L, 2L)));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(1L, 10L, 5L));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
        verify(documentMapper, never()).softDelete(anyLong(), anyLong());
    }

    @Test
    void authorCanDeleteOwnDocument() {
        when(access.requireMember(1L, 2L)).thenReturn(member(2L, "MEMBER"));
        when(documentMapper.findActive(1L, 10L)).thenReturn(Optional.of(document(10L, 2L)));

        service.delete(1L, 10L, 2L);

        verify(documentMapper).softDelete(1L, 10L);
        verify(auditService).record(eq(1L), eq(2L), eq("DOCUMENT_DELETED"), eq("DOCUMENT"), eq(10L), anyMap());
    }

    @Test
    void linkRequiresExistingTaskAndDocument() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, "MEMBER"));
        when(taskMapper.findActive(1L, 20L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.link(1L, 20L, 10L, 2L));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.errorCode());
        verify(documentMapper, never()).linkTaskDocument(anyLong(), anyLong(), anyLong());
    }

    @Test
    void repeatedUnlinkIsIdempotent() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, "MEMBER"));
        when(taskMapper.findActive(1L, 20L)).thenReturn(Optional.of(new com.teamflow.task.entity.TaskEntity()));
        when(documentMapper.findActive(1L, 10L)).thenReturn(Optional.of(document(10L, 2L)));
        when(documentMapper.unlinkTaskDocument(1L, 20L, 10L)).thenReturn(0);

        service.unlink(1L, 20L, 10L, 2L);

        verify(documentMapper).unlinkTaskDocument(1L, 20L, 10L);
    }

    @Test
    void listUsesWorkspaceScopedPagination() {
        when(access.requireMember(1L, 2L)).thenReturn(member(2L, "MEMBER"));
        when(documentMapper.count(1L)).thenReturn(1L);
        when(documentMapper.findPage(1L, 20, 0L)).thenReturn(List.of(document(10L, 2L)));

        assertEquals(1, service.list(1L, 2L, PageQuery.of(0, 20, null)).items().size());
    }

    @Test
    void staleVersionUpdateReturns409() {
        when(access.requireAtLeast(1L, 2L, WorkspaceRole.MEMBER)).thenReturn(member(2L, "MEMBER"));
        when(documentMapper.findActive(1L, 10L)).thenReturn(Optional.of(document(10L, 2L)));
        when(documentMapper.update(1L, 10L, "Doc", "content", 2L, 3L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(1L, 10L, 2L,
                new UpdateDocumentRequest("Doc", "content", 3L)));

        assertEquals(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, ex.errorCode());
    }

    private static DocumentEntity document(Long id, Long createdBy) {
        DocumentEntity document = new DocumentEntity();
        document.setId(id);
        document.setWorkspaceId(1L);
        document.setTitle("Doc");
        document.setContentMd("");
        document.setCreatedBy(createdBy);
        document.setUpdatedBy(createdBy);
        document.setCreatedAt(Instant.now());
        document.setUpdatedAt(Instant.now());
        document.setVersion(0L);
        return document;
    }

    private static WorkspaceMemberEntity member(Long userId, String role) {
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(1L);
        member.setUserId(userId);
        member.setRole(role);
        return member;
    }
}
