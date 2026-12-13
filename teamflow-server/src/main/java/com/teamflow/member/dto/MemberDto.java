package com.teamflow.member.dto;

import com.teamflow.member.mapper.MemberRow;

import java.time.Instant;

/** 工作区成员视图，包含用户展示信息与角色。 */
public record MemberDto(Long userId, String email, String displayName, String role, Instant joinedAt) {

    public static MemberDto from(MemberRow row) {
        return new MemberDto(row.getUserId(), row.getEmail(), row.getDisplayName(), row.getRole(), row.getJoinedAt());
    }
}
