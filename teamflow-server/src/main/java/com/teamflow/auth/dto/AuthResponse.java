package com.teamflow.auth.dto;

import com.teamflow.user.dto.UserProfileDto;

/**
 * 登录/刷新的返回体：Access Token 走响应体，Refresh Token 只通过 HttpOnly Cookie 下发。
 */
public record AuthResponse(String accessToken, long expiresIn, UserProfileDto user) {
}
