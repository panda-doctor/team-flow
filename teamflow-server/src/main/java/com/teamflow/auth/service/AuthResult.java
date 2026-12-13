package com.teamflow.auth.service;

import com.teamflow.user.dto.UserProfileDto;

public record AuthResult(String accessToken, long expiresIn, UserProfileDto user, String refreshToken) {
}
