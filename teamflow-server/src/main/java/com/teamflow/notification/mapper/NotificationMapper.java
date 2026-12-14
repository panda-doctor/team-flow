package com.teamflow.notification.mapper;

import com.teamflow.notification.entity.NotificationEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** notifications 表访问：插入幂等，查询始终绑定当前用户。 */
@Mapper
public interface NotificationMapper {

    int insertIgnore(@Param("workspaceId") Long workspaceId,
                     @Param("userId") Long userId,
                     @Param("sourceEventId") UUID sourceEventId,
                     @Param("type") String type,
                     @Param("payload") String payload);

    List<NotificationEntity> findPage(@Param("userId") Long userId,
                                      @Param("limit") int limit,
                                      @Param("offset") long offset);

    long count(@Param("userId") Long userId);

    long countUnread(@Param("userId") Long userId);

    long countByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    int markRead(@Param("id") Long id, @Param("userId") Long userId, @Param("readAt") Instant readAt);

    int markAllRead(@Param("userId") Long userId, @Param("readAt") Instant readAt);
}
