package com.teamflow.auth.service;

import com.teamflow.user.dto.UserProfileDto;

/** 认证成功后的内部结果：refreshToken 仅供 Controller 写 Cookie，不进入响应体。 */
public record AuthResult(String accessToken, long expiresIn, UserProfileDto user, String refreshToken) {
}
