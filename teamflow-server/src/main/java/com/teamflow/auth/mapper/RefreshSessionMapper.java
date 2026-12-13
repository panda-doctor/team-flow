package com.teamflow.auth.mapper;

import com.teamflow.auth.entity.RefreshSessionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Mapper
public interface RefreshSessionMapper {

    int insert(RefreshSessionEntity session);

    Optional<RefreshSessionEntity> findByTokenHash(@Param("tokenHash") String tokenHash);

    /** 原子消费：只有仍有效的会话能被置为已撤销，返回 1 表示本次请求胜出。 */
    int consume(@Param("id") Long id);

    int revokeFamily(@Param("tokenFamily") UUID tokenFamily);

    int revokeByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    List<RefreshSessionEntity> findActiveByUser(@Param("userId") Long userId, @Param("now") Instant now);
}
