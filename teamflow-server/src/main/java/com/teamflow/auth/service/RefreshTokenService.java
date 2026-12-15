package com.teamflow.auth.service;

import com.teamflow.auth.entity.RefreshSessionEntity;
import com.teamflow.auth.mapper.RefreshSessionMapper;
import com.teamflow.common.crypto.Tokens;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.config.JwtProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Refresh Token 轮换与重放检测，见 docs/TECHNICAL_DESIGN.md 6.1。
 * 数据库只保存令牌哈希；重放已撤销的令牌会撤销整个令牌族。
 */
@Service
public class RefreshTokenService {

    /**
     * 并发刷新落入同一令牌族时，刚被消费的旧令牌在极短窗口内再次出现，
     * 应视为客户端并发重试而不是攻击者重放；窗口过后仍按重放撤销整族。
     */
    private static final Duration CONCURRENT_REUSE_GRACE = Duration.ofSeconds(5);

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

    @Transactional
    public RotatedSession rotate(String rawToken, String userAgent, String ipAddress) {
        String tokenHash = hash(rawToken);
        RefreshSessionEntity initial = sessionMapper.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌无效"));

        // 刷新、后续令牌签发和重放检测在同一令牌族锁内完成，避免并发请求互相撤销。
        sessionMapper.lockFamily(initial.getTokenFamily());
        RefreshSessionEntity session = sessionMapper.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌无效"));
        Instant now = Instant.now();

        if (session.getRevokedAt() != null) {
            if (isConcurrentReuse(session, now)) {
                throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌正在轮换，请使用最新令牌重试");
            }
            sessionRevocationService.revokeFamily(session.getTokenFamily());
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "检测到刷新令牌重放，已撤销该会话族");
        }
        if (!session.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌已过期");
        }
        if (sessionMapper.consume(session.getId()) == 0) {
            // 理论上同一令牌族已被锁串行化；仍可能因过期边界或其他写路径失败，按同一规则区分。
            if (isConcurrentReuse(session, now)) {
                throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌正在轮换，请使用最新令牌重试");
            }
            sessionRevocationService.revokeFamily(session.getTokenFamily());
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "刷新令牌已被使用");
        }

        IssuedRefreshToken next = issue(session.getUserId(), session.getTokenFamily(), userAgent, ipAddress);
        return new RotatedSession(session.getUserId(), session.getTokenFamily(), next.rawToken());
    }

    private boolean isConcurrentReuse(RefreshSessionEntity session, Instant now) {
        if (session.getLastUsedAt() == null
                || session.getLastUsedAt().isBefore(now.minus(CONCURRENT_REUSE_GRACE))) {
            return false;
        }
        return sessionMapper.hasActiveInFamily(session.getTokenFamily(), now);
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        sessionMapper.findByTokenHash(hash(rawToken)).ifPresent(session -> {
            // 与并发刷新共用同一令牌族锁，确保登出后不会再签发同族新令牌。
            sessionMapper.lockFamily(session.getTokenFamily());
            sessionMapper.revokeFamily(session.getTokenFamily());
            sessionRevocationService.closeFamilyAfterCommit(session.getTokenFamily());
        });
    }

    private IssuedRefreshToken issue(Long userId, UUID tokenFamily, String userAgent, String ipAddress) {
        String rawToken = Tokens.randomToken();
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

    public static String hash(String rawToken) {
        return Tokens.sha256Hex(rawToken);
    }

    public record IssuedRefreshToken(String rawToken, UUID tokenFamily) {
    }

    public record RotatedSession(Long userId, UUID tokenFamily, String rawToken) {
    }
}
