package com.teamflow.auth.controller;

import com.teamflow.auth.dto.AuthResponse;
import com.teamflow.auth.dto.CsrfTokenResponse;
import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.auth.service.AuthResult;
import com.teamflow.auth.service.AuthService;
import com.teamflow.auth.support.ClientInfo;
import com.teamflow.auth.support.RefreshCookieFactory;
import com.teamflow.common.api.ApiResponse;
import com.teamflow.common.ratelimit.RateLimitService;
import com.teamflow.common.ratelimit.RateLimitedException;
import com.teamflow.config.CookieProperties;
import com.teamflow.user.dto.UserProfileDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * 认证接口，契约见 docs/API.md 第 2 节。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final AuthService authService;
    private final RefreshCookieFactory cookieFactory;
    private final CookieProperties cookieProperties;
    private final RateLimitService rateLimitService;

    public AuthController(AuthService authService, RefreshCookieFactory cookieFactory,
                          CookieProperties cookieProperties, RateLimitService rateLimitService) {
        this.authService = authService;
        this.cookieFactory = cookieFactory;
        this.cookieProperties = cookieProperties;
        this.rateLimitService = rateLimitService;
    }

    /**
     * 注册新用户
     * @param request
     * @param servletRequest
     * @return
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserProfileDto> register(@Valid @RequestBody RegisterRequest request,
                                                HttpServletRequest servletRequest) {
        limit("register", 5, servletRequest);
        return ApiResponse.success(authService.register(request));
    }

    /**
     * 登录并签发 Access Token，同时通过 Cookie 下发 Refresh Token
     * @param request
     * @param servletRequest
     * @return
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request,
                                                           HttpServletRequest servletRequest) {
        limit("login", 10, servletRequest);
        AuthResult result = authService.login(request,
                ClientInfo.userAgent(servletRequest), ClientInfo.ipOrNull(ClientInfo.ip(servletRequest)));
        return withRefreshCookie(result);
    }

    /**
     * 使用 Refresh Cookie 轮换令牌并签发新的 Access Token
     * @param refreshToken
     * @param servletRequest
     * @return
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @CookieValue(name = "${app.cookie.refresh-name:tf_refresh}", required = false) String refreshToken,
            HttpServletRequest servletRequest) {
        limit("refresh", 30, servletRequest);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new com.teamflow.common.error.BusinessException(
                    com.teamflow.common.error.ErrorCode.UNAUTHENTICATED, "缺少刷新令牌");
        }
        AuthResult result = authService.refresh(refreshToken,
                ClientInfo.userAgent(servletRequest), ClientInfo.ipOrNull(ClientInfo.ip(servletRequest)));
        return withRefreshCookie(result);
    }

    /**
     * 登出并撤销当前刷新令牌，清理 Refresh Cookie
     * @param refreshToken
     * @return
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "${app.cookie.refresh-name:tf_refresh}", required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.clearCookie().toString())
                .build();
    }

    /**
     * 获取 CSRF Token，供 refresh 与 logout 使用
     * @param servletRequest
     * @return
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfTokenResponse> csrf(jakarta.servlet.http.HttpServletRequest servletRequest) {
        CsrfToken csrfToken = (CsrfToken) servletRequest.getAttribute(CsrfToken.class.getName());
        if (csrfToken == null) {
            csrfToken = (CsrfToken) servletRequest.getAttribute("_csrf");
        }
        if (csrfToken == null) {
            throw new IllegalStateException("CSRF token is not available");
        }
        return ApiResponse.success(new CsrfTokenResponse(
                csrfToken.getHeaderName(), csrfToken.getParameterName(), csrfToken.getToken()));
    }

    private ResponseEntity<ApiResponse<AuthResponse>> withRefreshCookie(AuthResult result) {
        AuthResponse body = new AuthResponse(result.accessToken(), result.expiresIn(), result.user());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.refreshCookie(result.refreshToken()).toString())
                .body(ApiResponse.success(body));
    }

    private void limit(String scope, int limit, HttpServletRequest request) {
        String key = "rate:auth:" + scope + ":ip:" + ClientInfo.ip(request);
        rateLimitService.tryConsume(key, limit, WINDOW)
                .ifPresent(retryAfter -> {
                    throw new RateLimitedException(retryAfter);
                });
    }
}
