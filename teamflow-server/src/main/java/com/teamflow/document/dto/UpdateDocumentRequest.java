package com.teamflow.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 更新文档（全量覆盖 title/contentMd）。 */
public record UpdateDocumentRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 100_000) String contentMd,
        @NotNull @Min(0) Long version) {
}
