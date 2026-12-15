package com.teamflow.document;

import com.teamflow.audit.AuditService;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.document.dto.CreateDocumentRequest;
import com.teamflow.document.dto.DocumentDto;
import com.teamflow.document.dto.DocumentSummaryDto;
import com.teamflow.document.dto.UpdateDocumentRequest;
import com.teamflow.document.entity.DocumentEntity;
import com.teamflow.document.mapper.DocumentMapper;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.outbox.OutboxService;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文档模块入口：成员可读、MEMBER 及以上可写；删除同样要求 MEMBER 及以上，且限作者本人或 MANAGER 及以上。
 * 文档写操作与审计/Outbox 事件在同一事务提交。
 */
@Service
public class DocumentService {

    private final DocumentMapper documentMapper;
    private final TaskMapper taskMapper;
    private final WorkspaceAccess access;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ProjectMapper projectMapper;

    public DocumentService(DocumentMapper documentMapper, TaskMapper taskMapper, WorkspaceAccess access,
                           AuditService auditService, OutboxService outboxService, ProjectMapper projectMapper) {
        this.documentMapper = documentMapper;
        this.taskMapper = taskMapper;
        this.access = access;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.projectMapper = projectMapper;
    }

    public PageResponse<DocumentSummaryDto> list(Long workspaceId, Long userId, PageQuery page) {
        access.requireMember(workspaceId, userId);
        long total = documentMapper.count(workspaceId);
        List<DocumentSummaryDto> items = documentMapper.findPage(workspaceId, page.size(), page.offset()).stream()
                .map(DocumentSummaryDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    public DocumentDto get(Long workspaceId, Long documentId, Long userId) {
        access.requireMember(workspaceId, userId);
        return DocumentDto.from(requireDocument(workspaceId, documentId));
    }

    @Transactional
    public DocumentDto create(Long workspaceId, Long userId, CreateDocumentRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        DocumentEntity document = new DocumentEntity();
        document.setWorkspaceId(workspaceId);
        document.setTitle(request.title().trim());
        document.setContentMd(request.contentMd() == null ? "" : request.contentMd());
        document.setCreatedBy(userId);
        document.setUpdatedBy(userId);
        documentMapper.insert(document);

        auditService.record(workspaceId, userId, "DOCUMENT_CREATED", "DOCUMENT", document.getId(),
                Map.of("title", document.getTitle()));
        outboxService.append("DOCUMENT_CREATED", workspaceId, "DOCUMENT", document.getId(), userId,
                List.of(), Map.of("title", document.getTitle()));
        return DocumentDto.from(requireDocument(workspaceId, document.getId()));
    }

    @Transactional
    public DocumentDto update(Long workspaceId, Long documentId, Long userId, UpdateDocumentRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        DocumentEntity document = requireDocument(workspaceId, documentId);
        String content = request.contentMd() == null ? "" : request.contentMd();
        int rows = documentMapper.update(workspaceId, documentId, request.title().trim(), content, userId,
                request.version());
        if (rows == 0) {
            documentMapper.findActive(workspaceId, documentId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在"));
            throw new BusinessException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, "文档已被其他人修改，请刷新后重试");
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("title", request.title().trim());
        changes.put("contentLength", content.length());
        changes.put("version", request.version() + 1);
        auditService.record(workspaceId, userId, "DOCUMENT_UPDATED", "DOCUMENT", documentId, changes);
        outboxService.append("DOCUMENT_UPDATED", workspaceId, "DOCUMENT", documentId, userId,
                List.of(), Map.of("title", request.title().trim()));
        return DocumentDto.from(requireDocument(workspaceId, documentId));
    }

    @Transactional
    public void delete(Long workspaceId, Long documentId, Long userId) {
        WorkspaceMemberEntity member = access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        DocumentEntity document = requireDocument(workspaceId, documentId);
        boolean author = document.getCreatedBy().equals(userId);
        if (!author && !WorkspaceAccess.isAtLeast(member.getRole(), WorkspaceRole.MANAGER)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有作者或 MANAGER 及以上可以删除文档");
        }
        if (documentMapper.softDelete(workspaceId, documentId) == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在或已删除");
        }
        auditService.record(workspaceId, userId, "DOCUMENT_DELETED", "DOCUMENT", documentId,
                Map.of("title", document.getTitle()));
        outboxService.append("DOCUMENT_DELETED", workspaceId, "DOCUMENT", documentId, userId, List.of(),
                Map.of("title", document.getTitle()));
    }

    public List<DocumentDto> taskDocuments(Long workspaceId, Long taskId, Long userId) {
        access.requireMember(workspaceId, userId);
        requireTask(workspaceId, taskId);
        return documentMapper.findDocumentsByTask(workspaceId, taskId).stream()
                .map(DocumentDto::from)
                .toList();
    }

    public List<Long> documentTasks(Long workspaceId, Long documentId, Long userId) {
        access.requireMember(workspaceId, userId);
        requireDocument(workspaceId, documentId);
        return documentMapper.findTaskIdsByDocument(workspaceId, documentId);
    }

    @Transactional
    public void link(Long workspaceId, Long taskId, Long documentId, Long userId) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireDocument(workspaceId, documentId);
        requireActiveProjectForTask(workspaceId, task);
        if (documentMapper.linkTaskDocument(workspaceId, taskId, documentId) > 0) {
            auditService.record(workspaceId, userId, "TASK_DOCUMENT_LINKED", "TASK", taskId,
                    Map.of("documentId", documentId));
            outboxService.append("TASK_DOCUMENT_LINKED", workspaceId, "DOCUMENT", documentId, userId,
                    List.of(), Map.of("taskId", taskId, "documentId", documentId));
        }
    }

    @Transactional
    public void unlink(Long workspaceId, Long taskId, Long documentId, Long userId) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireDocument(workspaceId, documentId);
        requireActiveProjectForTask(workspaceId, task);
        if (documentMapper.unlinkTaskDocument(workspaceId, taskId, documentId) > 0) {
            auditService.record(workspaceId, userId, "TASK_DOCUMENT_UNLINKED", "TASK", taskId,
                    Map.of("documentId", documentId));
            outboxService.append("TASK_DOCUMENT_UNLINKED", workspaceId, "DOCUMENT", documentId, userId,
                    List.of(), Map.of("taskId", taskId, "documentId", documentId));
        }
    }

    private DocumentEntity requireDocument(Long workspaceId, Long documentId) {
        return documentMapper.findActive(workspaceId, documentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "文档不存在"));
    }

    private TaskEntity requireTask(Long workspaceId, Long taskId) {
        return taskMapper.findActive(workspaceId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "任务不存在"));
    }

    private void requireActiveProjectForTask(Long workspaceId, TaskEntity task) {
        ProjectEntity project = projectMapper.findActive(workspaceId, task.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
        if ("ARCHIVED".equals(project.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "项目已归档，不能修改任务文档关联");
        }
    }
}
