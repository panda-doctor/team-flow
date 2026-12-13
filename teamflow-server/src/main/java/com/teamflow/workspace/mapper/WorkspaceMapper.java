package com.teamflow.workspace.mapper;

import com.teamflow.workspace.entity.WorkspaceEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** workspaces 表访问；所有查询默认排除已软删除的工作区。 */
@Mapper
public interface WorkspaceMapper {

    int insert(WorkspaceEntity workspace);

    Optional<WorkspaceEntity> findActiveById(@Param("id") Long id);

    List<WorkspaceSummaryRow> findActiveByMember(@Param("userId") Long userId);

    int update(@Param("id") Long id, @Param("name") String name, @Param("description") String description);

    int softDelete(@Param("id") Long id);

    int updateOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    int softDeleteProjects(@Param("workspaceId") Long workspaceId);

    int softDeleteTasks(@Param("workspaceId") Long workspaceId);

    int softDeleteComments(@Param("workspaceId") Long workspaceId);

    int softDeleteDocuments(@Param("workspaceId") Long workspaceId);
}
