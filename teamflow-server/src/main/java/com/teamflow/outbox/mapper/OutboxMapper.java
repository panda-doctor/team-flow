package com.teamflow.outbox.mapper;

import com.teamflow.outbox.entity.OutboxEventEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** outbox_events 表访问：worker 用 FOR UPDATE SKIP LOCKED 领取待投递事件。 */
@Mapper
public interface OutboxMapper {

    int insert(OutboxEventEntity event);

    List<OutboxEventEntity>     claimBatch(@Param("now") Instant now,
                                       @Param("leaseUntil") Instant leaseUntil,
                                       @Param("limit") int limit);

    int markPublished(@Param("id") Long id, @Param("publishedAt") Instant publishedAt);

    int markRetry(@Param("id") Long id,
                  @Param("retryCount") int retryCount,
                  @Param("status") String status,
                  @Param("nextAttemptAt") Instant nextAttemptAt);
}
