package com.teamflow.task.mapper;

import com.teamflow.task.entity.TaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Mapper
public interface TaskMapper {

    int insert(TaskEntity task);

    Optional<TaskEntity> findActive(@Param("workspaceId") Long workspaceId, @Param("id") Long id);

    List<TaskEntity> findPage(@Param("workspaceId") Long workspaceId,
                              @Param("projectId") Long projectId,
                              @Param("status") String status,
                              @Param("priority") String priority,
                              @Param("assigneeId") Long assigneeId,
                              @Param("orderBy") String orderBy,
                              @Param("limit") int limit,
                              @Param("offset") long offset);

    long count(@Param("workspaceId") Long workspaceId,
               @Param("projectId") Long projectId,
               @Param("status") String status,
               @Param("priority") String priority,
               @Param("assigneeId") Long assigneeId);

    int updateFields(@Param("workspaceId") Long workspaceId,
                     @Param("id") Long id,
                     @Param("expectedVersion") Long expectedVersion,
                     @Param("title") String title,
                     @Param("description") String description,
                     @Param("priority") String priority,
                     @Param("assigneeId") Long assigneeId,
                     @Param("dueDate") LocalDate dueDate);

    int move(@Param("workspaceId") Long workspaceId,
             @Param("id") Long id,
             @Param("expectedVersion") Long expectedVersion,
             @Param("status") String status,
             @Param("position") long position);

    int softDelete(@Param("workspaceId") Long workspaceId, @Param("id") Long id);

    Long maxPosition(@Param("workspaceId") Long workspaceId,
                     @Param("projectId") Long projectId,
                     @Param("status") String status);

    int updatePosition(@Param("workspaceId") Long workspaceId, @Param("id") Long id, @Param("position") long position);

    /** 成员被移除时清空其活跃任务负责人，递增 version 并返回受影响任务供审计/Outbox 使用。 */
    List<TaskEntity> clearAssignee(@Param("workspaceId") Long workspaceId,
                                  @Param("assigneeId") Long assigneeId);

    List<ColumnTask> findColumn(@Param("workspaceId") Long workspaceId,
                                @Param("projectId") Long projectId,
                                @Param("status") String status,
                                @Param("excludeId") Long excludeId);

    /** 事务级 advisory lock：串行化同一看板列的排序操作。 */
    boolean lockBoard(@Param("key") String key);

    /** 设置事务级锁等待上限，超时由全局异常处理映射为 409。 */
    String setLockTimeout();
}
