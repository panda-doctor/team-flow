package com.teamflow.invitation.mapper;

import com.teamflow.invitation.entity.InvitationEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** workspace_invitations 表访问；按 token_hash 查询，原始令牌不落库。 */
@Mapper
public interface InvitationMapper {

    int insert(InvitationEntity invitation);

    Optional<InvitationEntity> findByTokenHash(@Param("tokenHash") String tokenHash);

    List<InvitationEntity> findPendingByWorkspace(@Param("workspaceId") Long workspaceId);

    Optional<InvitationEntity> findByIdAndWorkspace(@Param("id") Long id, @Param("workspaceId") Long workspaceId);

    int markAccepted(@Param("id") Long id);

    int markRevoked(@Param("id") Long id, @Param("workspaceId") Long workspaceId);

    int countPending(@Param("workspaceId") Long workspaceId, @Param("email") String email);

    /** 重新邀请前先关闭已过期但仍占用 pending 唯一约束的邀请。 */
    int revokeExpired(@Param("workspaceId") Long workspaceId, @Param("email") String email);
}
