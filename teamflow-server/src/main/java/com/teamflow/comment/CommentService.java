package com.teamflow.comment;

import com.teamflow.comment.dto.CommentDto;
import com.teamflow.comment.dto.CreateCommentRequest;
import com.teamflow.comment.entity.CommentEntity;
import com.teamflow.comment.mapper.CommentMapper;
import com.teamflow.common.api.PageResponse;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.member.entity.WorkspaceMemberEntity;
import com.teamflow.outbox.OutboxService;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 评论模块入口：成员可读、MEMBER 及以上可写；删除同样要求 MEMBER 及以上，且限作者本人或 ADMIN 及以上。
 * 评论写入与 Outbox 事件在同一事务提交，事件由投递器异步推送。
 */
@Service
public class CommentService {

    private final CommentMapper commentMapper;
    private final TaskMapper taskMapper;
    private final WorkspaceAccess access;
    private final OutboxService outboxService;
    private final ProjectMapper projectMapper;

    public CommentService(CommentMapper commentMapper, TaskMapper taskMapper,
                          WorkspaceAccess access, OutboxService outboxService, ProjectMapper projectMapper) {
        this.commentMapper = commentMapper;
        this.taskMapper = taskMapper;
        this.access = access;
        this.outboxService = outboxService;
        this.projectMapper = projectMapper;
    }

    public PageResponse<CommentDto> list(Long workspaceId, Long taskId, Long userId, PageQuery page) {
        access.requireMember(workspaceId, userId);
        requireTask(workspaceId, taskId);
        long total = commentMapper.count(workspaceId, taskId);
        List<CommentDto> items = commentMapper.findPage(workspaceId, taskId, page.size(), page.offset()).stream()
                .map(CommentDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    @Transactional
    public CommentDto create(Long workspaceId, Long taskId, Long userId, CreateCommentRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        ProjectEntity project = projectMapper.findActive(workspaceId, task.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
        if ("ARCHIVED".equals(project.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "项目已归档，不能发表评论");
        }

        CommentEntity comment = new CommentEntity();
        comment.setWorkspaceId(workspaceId);
        comment.setTaskId(taskId);
        comment.setAuthorId(userId);
        comment.setContent(request.content().trim());
        commentMapper.insert(comment);

        List<Long> recipients = new ArrayList<>();
        if (task.getAssigneeId() != null) {
            recipients.add(task.getAssigneeId());
        }
        if (task.getCreatedBy() != null) {
            recipients.add(task.getCreatedBy());
        }
        recipients = new ArrayList<>(new LinkedHashSet<>(recipients));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("message", "在任务「" + task.getTitle() + "」中发表了评论");
        data.put("taskId", taskId);
        data.put("taskTitle", task.getTitle());
        data.put("commentId", comment.getId());
        recipients.removeIf(id -> id.equals(userId));
        outboxService.append("COMMENT_ADDED", workspaceId, "COMMENT", comment.getId(), userId, recipients, data);

        return CommentDto.from(commentMapper.findActive(workspaceId, taskId, comment.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "评论不存在")));
    }

    @Transactional
    public void delete(Long workspaceId, Long taskId, Long userId, Long commentId) {
        WorkspaceMemberEntity member = access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        CommentEntity comment = commentMapper.findActive(workspaceId, taskId, commentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "评论不存在"));
        boolean author = comment.getAuthorId().equals(userId);
        if (!author && !WorkspaceAccess.isAtLeast(member.getRole(), WorkspaceRole.ADMIN)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有作者或 ADMIN 及以上可以删除评论");
        }
        ProjectEntity project = projectMapper.findActive(workspaceId, task.getProjectId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
        if ("ARCHIVED".equals(project.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "项目已归档，不能删除评论");
        }
        if (commentMapper.softDelete(workspaceId, commentId) == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "评论不存在或已删除");
        }
        outboxService.append("COMMENT_DELETED", workspaceId, "COMMENT", commentId, userId, List.of(),
                Map.of("taskId", taskId));
    }

    private TaskEntity requireTask(Long workspaceId, Long taskId) {
        return taskMapper.findActive(workspaceId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "任务不存在"));
    }

}
