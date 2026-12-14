package com.teamflow.comment.mapper;

import com.teamflow.comment.entity.CommentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** comments 表访问：按任务分页，包含软删除行用于展示占位。 */
@Mapper
public interface CommentMapper {

    int insert(CommentEntity comment);

    List<CommentEntity> findPage(@Param("workspaceId") Long workspaceId,
                                 @Param("taskId") Long taskId,
                                 @Param("limit") int limit,
                                 @Param("offset") long offset);

    long count(@Param("workspaceId") Long workspaceId, @Param("taskId") Long taskId);

    Optional<CommentEntity> findActive(@Param("workspaceId") Long workspaceId,
                                       @Param("taskId") Long taskId,
                                       @Param("commentId") Long commentId);

    int softDelete(@Param("workspaceId") Long workspaceId, @Param("commentId") Long commentId);
}
