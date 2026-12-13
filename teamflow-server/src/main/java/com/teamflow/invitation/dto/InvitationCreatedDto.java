package com.teamflow.invitation.dto;

import java.time.Instant;

/** 创建邀请的响应：raw token 只返回这一次，数据库只保存哈希。 */
public record InvitationCreatedDto(Long id, String email, String role, Instant expiresAt, String token) {
}
