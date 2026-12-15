package com.teamflow.auth.dto;

import com.teamflow.common.validation.Utf8ByteLength;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 登录请求体；密码只用于比对 BCrypt 哈希，不落库也不记录日志。 */
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 64)
        @Utf8ByteLength(max = 72, message = "密码不能超过 72 字节") String password) {
}
