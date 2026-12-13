package com.teamflow.project.dto;

import com.teamflow.domain.enums.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 更新项目；ARCHIVED 为只读标记，不删除数据。 */
public record UpdateProjectRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        @NotNull ProjectStatus status) {
}
