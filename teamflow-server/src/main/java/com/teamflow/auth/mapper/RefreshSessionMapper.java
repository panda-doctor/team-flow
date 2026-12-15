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

    Optional<RefreshSessionEntity> findActiveByIdAndUser(@Param("id") Long id,
                                                         @Param("userId") Long userId,
                                                         @Param("now") Instant now);

    /** 原子消费：只有仍有效的会话能被置为已撤销，返回 1 表示本次请求胜出。 */
    int consume(@Param("id") Long id);

    /** 以令牌族为粒度串行化刷新与重放检测，锁为当前事务级 advisory lock。 */
    boolean lockFamily(@Param("tokenFamily") UUID tokenFamily);

    boolean hasActiveInFamily(@Param("tokenFamily") UUID tokenFamily, @Param("now") Instant now);

    /** Access Token 资源服务器校验：令牌族仍有活跃会话且用户仍为 ACTIVE。 */
    boolean isAccessSessionActive(@Param("userId") Long userId,
                                  @Param("tokenFamily") UUID tokenFamily,
                                  @Param("now") Instant now);

    int revokeFamily(@Param("tokenFamily") UUID tokenFamily);

    List<RefreshSessionEntity> findActiveByUser(@Param("userId") Long userId, @Param("now") Instant now);
}
