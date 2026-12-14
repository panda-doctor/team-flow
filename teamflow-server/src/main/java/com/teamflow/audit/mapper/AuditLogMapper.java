package com.teamflow.audit.mapper;

import com.teamflow.audit.entity.AuditLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** audit_logs 表访问：按工作区倒序分页。 */
@Mapper
public interface AuditLogMapper {

    int insert(AuditLogEntity log);

    List<AuditLogEntity> findPage(@Param("workspaceId") Long workspaceId,
                                  @Param("limit") int limit,
                                  @Param("offset") long offset);

    long count(@Param("workspaceId") Long workspaceId);
}
