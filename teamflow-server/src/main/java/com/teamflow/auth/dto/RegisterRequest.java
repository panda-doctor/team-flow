package com.teamflow.auth.dto;

import com.teamflow.common.validation.Utf8ByteLength;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 注册请求体；密码至少 8 位且同时包含字母与数字，由服务端再次校验。 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 64)
        @Utf8ByteLength(max = 72, message = "密码不能超过 72 字节")
        @Pattern(regexp = ".*[A-Za-z].*", message = "密码必须包含字母")
        @Pattern(regexp = ".*[0-9].*", message = "密码必须包含数字")
        String password,
        @NotBlank @Size(max = 100) String displayName) {
}
