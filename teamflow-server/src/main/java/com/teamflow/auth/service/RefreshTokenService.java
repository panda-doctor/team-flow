package com.teamflow.auth.service;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.config.JwtProperties;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh Token 轮换与重放检测，见 docs/TECHNICAL_DESIGN.md 6.1。
 * 数据库只保存令牌哈希；重放已撤销的令牌会撤销整个令牌族。
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final RefreshSessionMapper sessionMapper;
    private final JwtProperties jwtProperties;
    private final SessionRevocationService sessionRevocationService;

    public RefreshTokenService(RefreshSessionMapper sessionMapper, JwtProperties jwtProperties,
                               SessionRevocationService sessionRevocationService) {
        this.sessionMapper = sessionMapper;
        this.jwtProperties = jwtProperties;
        this.sessionRevocationService = sessionRevocationService;
    }

    public IssuedRefreshToken issue(Long userId, String userAgent, String ipAddress) {
        return issue(userId, UUID.randomUUID(), userAgent, ipAddress);
    }

    public RotatedSession rotate(String rawToken, String userAgent, String ipAddress) {
        RefreshSessionEntity session = sessionMapper.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌无效"));

        if (session.getRevokedAt() != null) {
            sessionRevocationService.revokeFamily(session.getTokenFamily());
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "检测到刷新令牌重放，已撤销该会话族");
        }
        if (session.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌已过期");
        }
        if (sessionMapper.consume(session.getId()) == 0) {
            // 并发刷新：另一个请求已经消费了该令牌
            sessionRevocationService.revokeFamily(session.getTokenFamily());
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌已被使用");
        }

        IssuedRefreshToken next = issue(session.getUserId(), session.getTokenFamily(), userAgent, ipAddress);
        return new RotatedSession(session.getUserId(), next.rawToken());
    }

    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        sessionMapper.findByTokenHash(hash(rawToken)).ifPresent(
                session -> sessionMapper.revokeByIdAndUser(session.getId(), session.getUserId()));
    }

    private IssuedRefreshToken issue(Long userId, UUID tokenFamily, String userAgent, String ipAddress) {
        String rawToken = newToken();
        RefreshSessionEntity session = new RefreshSessionEntity();
        session.setUserId(userId);
        session.setTokenHash(hash(rawToken));
        session.setTokenFamily(tokenFamily);
        session.setExpiresAt(Instant.now().plus(jwtProperties.refreshTtl()));
        session.setUserAgent(userAgent);
        session.setIpAddress(ipAddress);
        sessionMapper.insert(session);
        return new IssuedRefreshToken(rawToken, tokenFamily);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }

    public static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record IssuedRefreshToken(String rawToken, UUID tokenFamily) {
    }

    public record RotatedSession(Long userId, String rawToken) {
    }
}
