package com.teamflow.document.dto;

import com.teamflow.document.entity.DocumentEntity;

import java.time.Instant;

/** 文档视图。 */
public record DocumentDto(Long id, Long workspaceId, String title, String contentMd,
                          Long createdBy, Long updatedBy, Instant createdAt, Instant updatedAt,
                          Long version) {

    public static DocumentDto from(DocumentEntity document) {
        return new DocumentDto(document.getId(), document.getWorkspaceId(), document.getTitle(),
                document.getContentMd(), document.getCreatedBy(), document.getUpdatedBy(),
                document.getCreatedAt(), document.getUpdatedAt(), document.getVersion());
    }
}
