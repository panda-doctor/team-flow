package com.teamflow.project.mapper;

import com.teamflow.project.entity.ProjectEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** projects 表访问；orderBy 由 SortWhitelist 生成，不接受客户端原始输入。 */
@Mapper
public interface ProjectMapper {

    int insert(ProjectEntity project);

    Optional<ProjectEntity> findActive(@Param("workspaceId") Long workspaceId, @Param("id") Long id);

    List<ProjectEntity> findPage(@Param("workspaceId") Long workspaceId,
                                 @Param("status") String status,
                                 @Param("orderBy") String orderBy,
                                 @Param("limit") int limit,
                                 @Param("offset") long offset);

    long count(@Param("workspaceId") Long workspaceId, @Param("status") String status);

    int update(@Param("workspaceId") Long workspaceId,
               @Param("id") Long id,
               @Param("name") String name,
               @Param("description") String description,
               @Param("status") String status);

    int softDelete(@Param("workspaceId") Long workspaceId, @Param("id") Long id);

    /** 删除项目时级联软删其下任务，规则见 docs/TECHNICAL_DESIGN.md 5.7。 */
    int softDeleteTasks(@Param("workspaceId") Long workspaceId, @Param("projectId") Long projectId);
}
