package com.teamflow.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** 从 JWT subject 取当前用户 ID；操作者身份只信任令牌，不信任客户端参数。 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
