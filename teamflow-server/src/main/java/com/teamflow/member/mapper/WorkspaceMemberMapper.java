package com.teamflow.member.mapper;

import com.teamflow.member.entity.WorkspaceMemberEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** workspace_members 表访问；移除成员为软删除，唯一约束保持不变。 */
@Mapper
public interface WorkspaceMemberMapper {

    int insert(WorkspaceMemberEntity member);

    Optional<WorkspaceMemberEntity> findActive(@Param("workspaceId") Long workspaceId, @Param("userId") Long userId);

    /** 敏感成员变更在锁定工作区行后再锁定成员行，使用数据库最新角色而非缓存。 */
    Optional<WorkspaceMemberEntity> findActiveForUpdate(@Param("workspaceId") Long workspaceId,
                                                       @Param("userId") Long userId);

    List<MemberRow> findActiveByWorkspace(@Param("workspaceId") Long workspaceId);

    int updateRoleIfCurrent(@Param("workspaceId") Long workspaceId,
                            @Param("userId") Long userId,
                            @Param("expectedRole") String expectedRole,
                            @Param("role") String role);

    int softDeleteIfCurrent(@Param("workspaceId") Long workspaceId,
                            @Param("userId") Long userId,
                            @Param("expectedRole") String expectedRole);

    int softDeleteAllByWorkspace(@Param("workspaceId") Long workspaceId);

    /** 重新邀请已移除的成员时复用原行：清除 deleted_at 并更新角色。 */
    int upsert(WorkspaceMemberEntity member);
}
