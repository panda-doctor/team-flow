package com.teamflow.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 生产启动防线：即使环境变量配置不当，也不允许复用仓库公开的本地开发 JWT 密钥。
 * 无 profile 或缺失 JWT_SECRET 时由 JwtProperties 的校验阻止启动。
 */
@Component
@Profile("prod")
public class ProductionSecurityGuard {

    public static final String DEVELOPMENT_JWT_SECRET =
            "dev-only-teamflow-jwt-secret-change-me-32bytes";

    public ProductionSecurityGuard(JwtProperties properties,
                                   @Value("${app.websocket.allowed-origins}") String[] allowedOrigins) {
        if (DEVELOPMENT_JWT_SECRET.equals(properties.secret())) {
            throw new IllegalStateException("prod profile must not use the development JWT secret");
        }
        if (allowedOrigins == null || allowedOrigins.length == 0
                || Arrays.stream(allowedOrigins).anyMatch(origin -> origin == null || origin.isBlank() || "*".equals(origin.trim()))) {
            throw new IllegalStateException("prod profile must configure explicit APP_WEBSOCKET_ALLOWED_ORIGINS");
        }
    }
}
