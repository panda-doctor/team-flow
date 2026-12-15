package com.teamflow.auth.service;

import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.domain.enums.UserStatus;
import com.teamflow.user.api.UserModuleApi;
import com.teamflow.user.dto.UserProfileDto;
import com.teamflow.user.entity.UserEntity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 认证模块入口：注册、登录、JWT 签发、Refresh Token 轮换与重放检测、登出与 CSRF。
 * 本类负责用例编排与事务边界；令牌轮换细节由 {@link RefreshTokenService} 负责。
 */
@Service
public class AuthService {

    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserModuleApi userModuleApi;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenService accessTokenService;

    public AuthService(UserModuleApi userModuleApi, PasswordEncoder passwordEncoder,
                       RefreshTokenService refreshTokenService, AccessTokenService accessTokenService) {
        this.userModuleApi = userModuleApi;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.accessTokenService = accessTokenService;
    }

    @Transactional
    public UserProfileDto register(RegisterRequest request) {
        requireBcryptCompatiblePassword(request.password());
        String email = normalizeEmail(request.email());
        if (userModuleApi.findByEmail(email).isPresent()) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该邮箱已注册");
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName().trim());
        user.setStatus(UserStatus.ACTIVE.name());
        try {
            userModuleApi.insert(user);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该邮箱已注册");
        }
        return UserProfileDto.from(user);
    }

    @Transactional
    public AuthResult login(LoginRequest request, String userAgent, String ipAddress) {
        requireBcryptCompatiblePassword(request.password());
        UserEntity user = userModuleApi.findByEmail(normalizeEmail(request.email())).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "邮箱或密码错误");
        }
        requireActive(user);

        RefreshTokenService.IssuedRefreshToken refreshToken =
                refreshTokenService.issue(user.getId(), userAgent, ipAddress);
        String accessToken = accessTokenService.issue(user, refreshToken.tokenFamily());
        return new AuthResult(accessToken, accessTokenService.accessTtlSeconds(),
                UserProfileDto.from(user), refreshToken.rawToken());
    }

    @Transactional
    public AuthResult refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        RefreshTokenService.RotatedSession rotated =
                refreshTokenService.rotate(rawRefreshToken, userAgent, ipAddress);
        UserEntity user = userModuleApi.findById(rotated.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "会话已失效"));
        requireActive(user);
        String accessToken = accessTokenService.issue(user, rotated.tokenFamily());
        return new AuthResult(accessToken, accessTokenService.accessTtlSeconds(),
                UserProfileDto.from(user), rotated.rawToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private static void requireActive(UserEntity user) {
        if (!UserStatus.ACTIVE.name().equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
    }

    private static void requireBcryptCompatiblePassword(String password) {
        if (password != null && password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "密码不能超过 72 字节");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
