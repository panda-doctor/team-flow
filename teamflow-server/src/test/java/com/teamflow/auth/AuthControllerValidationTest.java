package com.teamflow.auth;

import com.teamflow.auth.controller.AuthController;
import com.teamflow.auth.service.AuthService;
import com.teamflow.auth.support.RefreshCookieFactory;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.error.GlobalExceptionHandler;
import com.teamflow.common.crypto.Tokens;
import com.teamflow.common.ratelimit.RateLimitService;
import com.teamflow.config.CookieProperties;
import com.teamflow.user.dto.UserProfileDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证接口契约测试（不启动 Spring 容器）：
 * 校验请求 DTO 约束、201/400/409 状态码与统一响应结构。
 */
class AuthControllerValidationTest {

    private MockMvc mockMvc;
    private AuthService authService;
    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        authService = Mockito.mock(AuthService.class);
        rateLimitService = Mockito.mock(RateLimitService.class);
        AuthController controller = new AuthController(
                authService,
                Mockito.mock(RefreshCookieFactory.class),
                new CookieProperties("tf_refresh", false, "Lax", "/api/auth", null),
                rateLimitService, 5, 10, 30);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void invalidEmailReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"Password123\",\"displayName\":\"A\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void weakPasswordReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"short\",\"displayName\":\"A\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void registerReturns201WithUserProfile() throws Exception {
        when(authService.register(any())).thenReturn(new UserProfileDto(7L, "a@example.com", "Alice"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"Password123\",\"displayName\":\"Alice\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.email").value("a@example.com"));
    }

    @Test
    void overlongAsciiPasswordRegistrationReturns400() throws Exception {
        String body = "{\"email\":\"a@example.com\",\"password\":\"" + "A1" + "a".repeat(71)
                + "\",\"displayName\":\"Alice\"}";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void multiBytePasswordOverBcryptLimitReturns400() throws Exception {
        String body = "{\"email\":\"a@example.com\",\"password\":\"" + "密".repeat(40) + "A1"
                + "\",\"displayName\":\"Alice\"}";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("72 字节")));
    }

    @Test
    void multiBytePasswordWithinBcryptLimitIsAccepted() throws Exception {
        when(authService.register(any())).thenReturn(new UserProfileDto(8L, "a@example.com", "Alice"));
        String body = "{\"email\":\"a@example.com\",\"password\":\"" + "密".repeat(20) + "A1"
                + "\",\"displayName\":\"Alice\"}";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void overlongLoginPasswordReturns400() throws Exception {
        String body = "{\"email\":\"a@example.com\",\"password\":\"" + "密".repeat(30) + "A1" + "\"}";

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void duplicateEmailMapsTo409() throws Exception {
        when(authService.register(any()))
                .thenThrow(new BusinessException(ErrorCode.BUSINESS_CONFLICT, "该邮箱已注册"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"Password123\",\"displayName\":\"Alice\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
    }

    @Test
    void loginWithoutBodyReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void authRateLimitsUseClientIpAndHashedNormalizedAccount() throws Exception {
        when(authService.register(any())).thenReturn(new UserProfileDto(7L, "a@example.com", "Alice"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Alice@Example.com\",\"password\":\"Password123\",\"displayName\":\"Alice\"}"))
                .andExpect(status().isCreated());

        verify(rateLimitService).tryConsume(eq("rate:auth:register:ip:127.0.0.1"), eq(5), any(Duration.class));
        verify(rateLimitService).tryConsume(
                eq("rate:auth:register:account:" + Tokens.sha256Hex("alice@example.com")),
                eq(5), any(Duration.class));
    }

    @Test
    void rateLimitedRegisterReturns429WithRetryAfter() throws Exception {
        when(rateLimitService.tryConsume(anyString(), eq(5), any(Duration.class)))
                .thenReturn(Optional.of(30L));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"Password123\",\"displayName\":\"Alice\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
