package com.teamflow.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 64)
        @Pattern(regexp = ".*[A-Za-z].*", message = "密码必须包含字母")
        @Pattern(regexp = ".*[0-9].*", message = "密码必须包含数字")
        String password,
        @NotBlank @Size(max = 100) String displayName) {
}
