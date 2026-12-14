package com.teamflow.document.dto;

import com.teamflow.document.entity.DocumentEntity;

import java.time.Instant;

/** 文档列表/搜索摘要：不返回完整正文，避免大响应与无用传输。 */
public record DocumentSummaryDto(Long id, Long workspaceId, String title, String summary,
                                 Long createdBy, Long updatedBy, Instant createdAt, Instant updatedAt,
                                 Long version) {

    private static final int SUMMARY_LENGTH = 160;

    public static DocumentSummaryDto from(DocumentEntity document) {
        return new DocumentSummaryDto(document.getId(), document.getWorkspaceId(), document.getTitle(),
                summaryOf(document.getContentMd()), document.getCreatedBy(), document.getUpdatedBy(),
                document.getCreatedAt(), document.getUpdatedAt(), document.getVersion());
    }

    static String summaryOf(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }
        String plain = markdown
                .replaceAll("(?m)^#{1,6}\\s*", "")
                .replaceAll("[*_`>~-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return plain.length() <= SUMMARY_LENGTH ? plain : plain.substring(0, SUMMARY_LENGTH) + "…";
    }
}
