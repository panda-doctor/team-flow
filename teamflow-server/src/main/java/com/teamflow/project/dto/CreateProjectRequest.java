package com.teamflow.project.dto;

import com.teamflow.domain.enums.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建项目；状态缺省为 ACTIVE。 */
public record CreateProjectRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        ProjectStatus status) {
}
