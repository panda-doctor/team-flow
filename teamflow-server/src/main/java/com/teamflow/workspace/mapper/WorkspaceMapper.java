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

    /** 包含软删除工作区，仅用于删除后审计授权的显式判定。 */
    Optional<WorkspaceEntity> findAnyById(@Param("id") Long id);

    /** 工作区级变更（成员/角色/所有权/删除）统一先锁定工作区行。 */
    Optional<WorkspaceEntity> findActiveForUpdate(@Param("id") Long id);

    List<WorkspaceSummaryRow> findActiveByMember(@Param("userId") Long userId);

    int update(@Param("id") Long id, @Param("name") String name, @Param("description") String description);

    int softDelete(@Param("id") Long id);

    int updateOwnerIfCurrent(@Param("id") Long id,
                             @Param("expectedOwnerId") Long expectedOwnerId,
                             @Param("ownerId") Long ownerId);

    int softDeleteProjects(@Param("workspaceId") Long workspaceId);

    int softDeleteTasks(@Param("workspaceId") Long workspaceId);

    int softDeleteComments(@Param("workspaceId") Long workspaceId);

    int softDeleteDocuments(@Param("workspaceId") Long workspaceId);
}
