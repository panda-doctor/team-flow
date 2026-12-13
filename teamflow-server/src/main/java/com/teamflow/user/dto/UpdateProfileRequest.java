package com.teamflow.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改当前用户资料；MVP 只允许改昵称。 */
public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String displayName) {
}
