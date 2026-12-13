package com.teamflow.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** 登录请求体；密码只用于比对 BCrypt 哈希，不落库也不记录日志。 */
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password) {
}
