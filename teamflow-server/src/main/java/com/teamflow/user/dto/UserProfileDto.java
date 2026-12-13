package com.teamflow.user.dto;

import com.teamflow.user.entity.UserEntity;

public record UserProfileDto(Long id, String email, String displayName) {

    public static UserProfileDto from(UserEntity user) {
        return new UserProfileDto(user.getId(), user.getEmail(), user.getDisplayName());
    }
}
