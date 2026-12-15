package com.teamflow.config;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Access Token 资源服务器校验：令牌族仍有活跃会话，且账号仍处于 ACTIVE。 */
@Component
public class JwtSessionValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_SESSION = new OAuth2Error(
            "invalid_token", "会话已失效或账号不可用", null);

    private final RefreshSessionMapper sessionMapper;

    public JwtSessionValidator(RefreshSessionMapper sessionMapper) {
        this.sessionMapper = sessionMapper;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        try {
            String subject = token.getSubject();
            String family = token.getClaimAsString("sid");
            if (subject == null || family == null) {
                return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
            }
            Long userId = Long.valueOf(subject);
            if (!sessionMapper.isAccessSessionActive(userId, UUID.fromString(family), Instant.now())) {
                return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
            }
            return OAuth2TokenValidatorResult.success();
        } catch (IllegalArgumentException ex) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }
    }
}
