package com.teamflow.user.dto;

import com.teamflow.user.entity.UserEntity;

/** 对外用户资料，只暴露 id、邮箱与昵称，不含密码哈希等内部字段。 */
public record UserProfileDto(Long id, String email, String displayName) {

    public static UserProfileDto from(UserEntity user) {
        return new UserProfileDto(user.getId(), user.getEmail(), user.getDisplayName());
    }
}
