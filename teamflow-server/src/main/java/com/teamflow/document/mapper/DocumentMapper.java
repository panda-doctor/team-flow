package com.teamflow.document.mapper;

import com.teamflow.document.entity.DocumentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** documents 与 task_documents 访问；所有文档 SQL 强制 workspace_id 与 deleted_at 过滤。 */
@Mapper
public interface DocumentMapper {

    int insert(DocumentEntity document);

    List<DocumentEntity> findPage(@Param("workspaceId") Long workspaceId,
                                  @Param("limit") int limit,
                                  @Param("offset") long offset);

    long count(@Param("workspaceId") Long workspaceId);

    Optional<DocumentEntity> findActive(@Param("workspaceId") Long workspaceId,
                                        @Param("documentId") Long documentId);

    int update(@Param("workspaceId") Long workspaceId,
               @Param("documentId") Long documentId,
               @Param("title") String title,
               @Param("contentMd") String contentMd,
               @Param("updatedBy") Long updatedBy,
               @Param("version") Long version);

    int softDelete(@Param("workspaceId") Long workspaceId, @Param("documentId") Long documentId);

    List<DocumentEntity> search(@Param("workspaceId") Long workspaceId,
                                @Param("pattern") String pattern,
                                @Param("query") String query,
                                @Param("limit") int limit,
                                @Param("offset") long offset);

    long countSearch(@Param("workspaceId") Long workspaceId, @Param("pattern") String pattern);

    int linkTaskDocument(@Param("workspaceId") Long workspaceId,
                         @Param("taskId") Long taskId,
                         @Param("documentId") Long documentId);

    int unlinkTaskDocument(@Param("workspaceId") Long workspaceId,
                           @Param("taskId") Long taskId,
                           @Param("documentId") Long documentId);

    List<DocumentEntity> findDocumentsByTask(@Param("workspaceId") Long workspaceId,
                                             @Param("taskId") Long taskId);

    List<Long> findTaskIdsByDocument(@Param("workspaceId") Long workspaceId,
                                     @Param("documentId") Long documentId);
}
