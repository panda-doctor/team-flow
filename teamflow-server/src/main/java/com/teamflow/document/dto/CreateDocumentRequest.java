package com.teamflow.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建文档；contentMd 允许为空，但长度受限。 */
public record CreateDocumentRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 100_000) String contentMd) {
}
