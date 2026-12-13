package com.teamflow.auth.dto;

import com.teamflow.user.dto.UserProfileDto;

public record AuthResponse(String accessToken, long expiresIn, UserProfileDto user) {
}
