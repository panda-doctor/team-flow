package com.teamflow.task.service;

import com.teamflow.common.api.PageResponse;
import com.teamflow.audit.AuditService;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.paging.PageQuery;
import com.teamflow.common.paging.SortWhitelist;
import com.teamflow.domain.enums.ProjectStatus;
import com.teamflow.domain.enums.TaskPriority;
import com.teamflow.domain.enums.TaskStatus;
import com.teamflow.domain.enums.WorkspaceRole;
import com.teamflow.domain.task.TaskStateMachine;
import com.teamflow.member.mapper.WorkspaceMemberMapper;
import com.teamflow.outbox.OutboxService;
import com.teamflow.project.entity.ProjectEntity;
import com.teamflow.project.mapper.ProjectMapper;
import com.teamflow.task.dto.CreateTaskRequest;
import com.teamflow.task.dto.MoveTaskRequest;
import com.teamflow.task.dto.TaskDto;
import com.teamflow.task.dto.TaskHistoryDto;
import com.teamflow.task.dto.UpdateTaskRequest;
import com.teamflow.task.entity.TaskEntity;
import com.teamflow.task.entity.TaskHistoryEntity;
import com.teamflow.task.mapper.ColumnTask;
import com.teamflow.task.mapper.TaskHistoryMapper;
import com.teamflow.task.mapper.TaskMapper;
import com.teamflow.workspace.security.WorkspaceAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 任务模块入口：任务 CRUD、状态机流转、看板排序、乐观锁与任务历史。
 * 状态只能通过状态机变更，写操作使用乐观锁；列内排序用 PostgreSQL 事务级 advisory lock 串行化。
 */
@Service
public class TaskService {

    private static final Map<String, String> SORTABLE = Map.of(
            "position", "position",
            "createdAt", "created_at",
            "updatedAt", "updated_at",
            "dueDate", "due_date",
            "priority", "CASE priority WHEN 'LOW' THEN 1 WHEN 'MEDIUM' THEN 2 "
                    + "WHEN 'HIGH' THEN 3 WHEN 'URGENT' THEN 4 ELSE 5 END",
            "status", "CASE status WHEN 'TODO' THEN 1 WHEN 'IN_PROGRESS' THEN 2 "
                    + "WHEN 'BLOCKED' THEN 3 WHEN 'DONE' THEN 4 WHEN 'CANCELLED' THEN 5 ELSE 6 END");

    private final TaskMapper taskMapper;
    private final TaskHistoryMapper historyMapper;
    private final ProjectMapper projectMapper;
    private final WorkspaceMemberMapper memberMapper;
    private final WorkspaceAccess access;
    private final OutboxService outboxService;
    private final AuditService auditService;

    public TaskService(TaskMapper taskMapper, TaskHistoryMapper historyMapper, ProjectMapper projectMapper,
                       WorkspaceMemberMapper memberMapper, WorkspaceAccess access, OutboxService outboxService,
                       AuditService auditService) {
        this.taskMapper = taskMapper;
        this.historyMapper = historyMapper;
        this.projectMapper = projectMapper;
        this.memberMapper = memberMapper;
        this.access = access;
        this.outboxService = outboxService;
        this.auditService = auditService;
    }

    public PageResponse<TaskDto> list(Long workspaceId, Long projectId, Long userId, PageQuery page,
                                      TaskStatus status, TaskPriority priority, Long assigneeId) {
        access.requireMember(workspaceId, userId);
        requireProject(workspaceId, projectId);
        String orderBy = SortWhitelist.resolve(page.sort(), SORTABLE, "position ASC", "id");
        String statusValue = status == null ? null : status.name();
        String priorityValue = priority == null ? null : priority.name();
        long total = taskMapper.count(workspaceId, projectId, statusValue, priorityValue, assigneeId);
        List<TaskDto> items = taskMapper.findPage(workspaceId, projectId, statusValue, priorityValue,
                        assigneeId, orderBy, page.size(), page.offset()).stream()
                .map(TaskDto::from)
                .toList();
        return PageResponse.of(items, page.page(), page.size(), total);
    }

    public TaskDto get(Long workspaceId, Long taskId, Long userId) {
        access.requireMember(workspaceId, userId);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireProject(workspaceId, task.getProjectId());
        return TaskDto.from(task);
    }

    @Transactional
    public TaskDto create(Long workspaceId, Long projectId, Long userId, CreateTaskRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        ProjectEntity project = requireProjectForShare(workspaceId, projectId);
        requireActiveProject(project);
        requireAssignee(workspaceId, request.assigneeId());

        taskMapper.setLockTimeout();
        taskMapper.lockBoard(boardKey(workspaceId, projectId, TaskStatus.TODO.name()));
        Long maxPosition = taskMapper.maxPosition(workspaceId, projectId, TaskStatus.TODO.name());

        TaskEntity task = new TaskEntity();
        task.setWorkspaceId(workspaceId);
        task.setProjectId(projectId);
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setStatus(TaskStatus.TODO.name());
        task.setPriority((request.priority() == null ? TaskPriority.MEDIUM : request.priority()).name());
        task.setAssigneeId(request.assigneeId());
        task.setDueDate(request.dueDate());
        task.setPosition((maxPosition == null ? 0L : maxPosition) + 1024L);
        task.setCreatedBy(userId);
        taskMapper.insert(task);
        auditService.record(workspaceId, userId, "TASK_CREATED", "TASK", task.getId(),
                Map.of("title", task.getTitle(), "status", task.getStatus()));
        List<Long> recipients = request.assigneeId() == null ? List.of() : List.of(request.assigneeId());
        outboxService.append("TASK_CREATED", workspaceId, "TASK", task.getId(), userId, recipients,
                Map.of("message", "新任务「" + task.getTitle() + "」", "taskId", task.getId(),
                        "title", task.getTitle(), "status", task.getStatus()));
        return TaskDto.from(requireTask(workspaceId, task.getId()));
    }

    @Transactional
    public TaskDto update(Long workspaceId, Long taskId, Long userId, UpdateTaskRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireActiveProject(requireProjectForShare(workspaceId, task.getProjectId()));
        requireAssignee(workspaceId, request.assigneeId());

        int rows = taskMapper.updateFields(workspaceId, taskId, request.version(), request.title().trim(),
                request.description(),
                request.priority().name(),
                request.assigneeId(), request.dueDate());
        if (rows == 0) {
            throwVersionConflictOrNotFound(workspaceId, taskId);
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("title", change(task.getTitle(), request.title().trim()));
        changes.put("description", change(task.getDescription(), request.description()));
        changes.put("priority", change(task.getPriority(), request.priority().name()));
        changes.put("assigneeId", change(task.getAssigneeId(), request.assigneeId()));
        changes.put("dueDate", change(task.getDueDate(), request.dueDate()));
        auditService.record(workspaceId, userId, "TASK_UPDATED", "TASK", taskId, changes);
        boolean assigneeChanged = request.assigneeId() != null
                && !request.assigneeId().equals(task.getAssigneeId());
        List<Long> recipients = assigneeChanged ? List.of(request.assigneeId()) : List.of();
        outboxService.append("TASK_UPDATED", workspaceId, "TASK", taskId, userId, recipients,
                Map.of("message", assigneeChanged ? "任务「" + request.title() + "」指派给你"
                                : "任务「" + request.title() + "」已更新",
                        "taskId", taskId, "title", request.title(), "version", request.version() + 1));
        return TaskDto.from(requireTask(workspaceId, taskId));
    }

    @Transactional
    public void delete(Long workspaceId, Long taskId, Long userId) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MANAGER);
        TaskEntity task = requireTask(workspaceId, taskId);
        // 归档项目允许删除任务用于清理，其余写操作（新建/修改/移动）在 ADR-015 中禁止
        if (taskMapper.softDelete(workspaceId, taskId) == 0) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "任务不存在或已删除");
        }
        auditService.record(workspaceId, userId, "TASK_DELETED", "TASK", taskId,
                Map.of("title", task.getTitle()));
        outboxService.append("TASK_DELETED", workspaceId, "TASK", taskId, userId, List.of(),
                Map.of("message", "任务「" + task.getTitle() + "」已删除", "taskId", taskId));
    }

    public List<TaskHistoryDto> history(Long workspaceId, Long taskId, Long userId) {
        access.requireMember(workspaceId, userId);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireProject(workspaceId, task.getProjectId());
        return historyMapper.findByTask(workspaceId, taskId).stream().map(TaskHistoryDto::from).toList();
    }

    @Transactional
    public TaskDto move(Long workspaceId, Long taskId, Long userId, MoveTaskRequest request) {
        access.requireAtLeast(workspaceId, userId, WorkspaceRole.MEMBER);
        TaskEntity task = requireTask(workspaceId, taskId);
        requireActiveProject(requireProjectForShare(workspaceId, task.getProjectId()));

        TaskStatus currentStatus = TaskStatus.valueOf(task.getStatus());
        TaskStatus targetStatus = request.targetStatus();
        boolean statusChanged = currentStatus != targetStatus;
        if (statusChanged) {
            TaskStateMachine.requireTransition(currentStatus, targetStatus);
        }

        List<String> lockKeys = new ArrayList<>();
        lockKeys.add(boardKey(workspaceId, task.getProjectId(), targetStatus.name()));
        if (statusChanged) {
            lockKeys.add(boardKey(workspaceId, task.getProjectId(), currentStatus.name()));
        }
        Collections.sort(lockKeys);
        taskMapper.setLockTimeout();
        for (String key : lockKeys) {
            taskMapper.lockBoard(key);
        }

        long position = computePosition(workspaceId, task.getProjectId(), targetStatus.name(),
                request.targetPosition(), taskId);
        int rows = taskMapper.move(workspaceId, taskId, request.version(), targetStatus.name(), position);
        if (rows == 0) {
            throwVersionConflictOrNotFound(workspaceId, taskId);
        }
        if (statusChanged) {
            TaskHistoryEntity history = new TaskHistoryEntity();
            history.setWorkspaceId(workspaceId);
            history.setTaskId(taskId);
            history.setOperatorId(userId);
            history.setOldStatus(currentStatus.name());
            history.setNewStatus(targetStatus.name());
            historyMapper.insert(history);
        }
        if (statusChanged) {
            auditService.record(workspaceId, userId, "TASK_STATUS_CHANGED", "TASK", taskId,
                    Map.of("from", currentStatus.name(), "to", targetStatus.name()));
        } else {
            auditService.record(workspaceId, userId, "TASK_REORDERED", "TASK", taskId,
                    Map.of("position", position));
        }
        if (statusChanged) {
            List<Long> recipients = new java.util.ArrayList<>();
            if (task.getAssigneeId() != null) {
                recipients.add(task.getAssigneeId());
            }
            if (task.getCreatedBy() != null) {
                recipients.add(task.getCreatedBy());
            }
            recipients.removeIf(id -> id.equals(userId));
            outboxService.append("TASK_STATUS_CHANGED", workspaceId, "TASK", taskId, userId,
                    recipients.stream().distinct().toList(),
                    Map.of("message", "任务「" + task.getTitle() + "」状态变更为 " + targetStatus.name(),
                            "taskId", taskId, "title", task.getTitle(), "status", targetStatus.name()));
        } else {
            // 同列重排不属于状态变更，使用独立事件，避免触发 TASK_STATUS_CHANGED 通知。
            outboxService.append("TASK_REORDERED", workspaceId, "TASK", taskId, userId, List.of(),
                    Map.of("message", "任务「" + task.getTitle() + "」已重新排序",
                            "taskId", taskId, "title", task.getTitle(), "status", targetStatus.name(),
                            "position", position));
        }
        return TaskDto.from(requireTask(workspaceId, taskId));
    }

    /**
     * 计算目标列中的新 position：取目标位置前后相邻任务的中间值；
     * 间隔不足时在同一把锁内按 1024 步长重排该列后重试。
     */
    private long computePosition(Long workspaceId, Long projectId, String status, long targetPosition, Long excludeId) {
        for (int attempt = 0; attempt < 3; attempt++) {
            List<ColumnTask> column = taskMapper.findColumn(workspaceId, projectId, status, excludeId);
            if (column.isEmpty()) {
                return 1024L;
            }
            int index = 0;
            while (index < column.size() && column.get(index).getPosition() < targetPosition) {
                index++;
            }
            if (index >= column.size()) {
                return column.get(column.size() - 1).getPosition() + 1024L;
            }
            if (index == 0) {
                long first = column.get(0).getPosition();
                if (first > 1) {
                    return first / 2;
                }
                reindex(workspaceId, column);
                continue;
            }
            long previous = column.get(index - 1).getPosition();
            long next = column.get(index).getPosition();
            if (next - previous > 1) {
                return previous + (next - previous) / 2;
            }
            reindex(workspaceId, column);
        }
        List<ColumnTask> column = taskMapper.findColumn(workspaceId, projectId, status, excludeId);
        return column.isEmpty() ? 1024L : column.get(column.size() - 1).getPosition() + 1024L;
    }

    private void reindex(Long workspaceId, List<ColumnTask> column) {
        long position = 1024L;
        for (ColumnTask item : column) {
            taskMapper.updatePosition(workspaceId, item.getId(), position);
            position += 1024L;
        }
    }

    private void throwVersionConflictOrNotFound(Long workspaceId, Long taskId) {
        taskMapper.findActive(workspaceId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "任务不存在"));
        throw new BusinessException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, "任务已被其他人修改，请刷新后重试");
    }

    private TaskEntity requireTask(Long workspaceId, Long taskId) {
        return taskMapper.findActive(workspaceId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "任务不存在"));
    }

    private ProjectEntity requireProject(Long workspaceId, Long projectId) {
        return projectMapper.findActive(workspaceId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
    }

    private ProjectEntity requireProjectForShare(Long workspaceId, Long projectId) {
        return projectMapper.findActiveForShare(workspaceId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "项目不存在"));
    }

    private void requireActiveProject(ProjectEntity project) {
        if (ProjectStatus.ARCHIVED.name().equals(project.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "项目已归档，不能修改任务");
        }
    }

    private void requireAssignee(Long workspaceId, Long assigneeId) {
        if (assigneeId != null && memberMapper.findActive(workspaceId, assigneeId).isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "负责人不是工作区成员");
        }
    }

    private static String boardKey(Long workspaceId, Long projectId, String status) {
        return "board:" + workspaceId + ":" + projectId + ":" + status;
    }

    private static Map<String, Object> change(Object oldValue, Object newValue) {
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("old", oldValue);
        diff.put("new", newValue);
        return diff;
    }
}
