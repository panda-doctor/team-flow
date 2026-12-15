package com.teamflow.auth.service;

import com.teamflow.auth.dto.LoginRequest;
import com.teamflow.auth.dto.RegisterRequest;
import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import com.teamflow.user.api.UserModuleApi;
import com.teamflow.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/** 认证用例测试：邮箱归一化、BCrypt 哈希、错误密码与禁用账号的拒绝路径。 */
class AuthServiceTest {

    @Mock
    private UserModuleApi userModuleApi;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private AccessTokenService accessTokenService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userModuleApi, passwordEncoder, refreshTokenService, accessTokenService);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userModuleApi.findByEmail("alice@example.com")).thenReturn(Optional.of(user("alice@example.com")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.register(new RegisterRequest("Alice@Example.com", "Password123", "Alice")));

        assertEquals(ErrorCode.BUSINESS_CONFLICT, ex.errorCode());
    }

    @Test
    void registerNormalizesEmailAndHashesPassword() {
        when(userModuleApi.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(userModuleApi.insert(any())).thenReturn(1);

        service.register(new RegisterRequest("  Alice@Example.com ", "Password123", " Alice "));

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userModuleApi).insert(captor.capture());
        UserEntity saved = captor.getValue();
        assertEquals("alice@example.com", saved.getEmail());
        assertEquals("Alice", saved.getDisplayName());
        assertNotEquals("Password123", saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("Password123", saved.getPasswordHash()));
    }

    @Test
    void loginRejectsWrongPassword() {
        when(userModuleApi.findByEmail("alice@example.com")).thenReturn(Optional.of(user("alice@example.com")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("alice@example.com", "wrong-password"), "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(userModuleApi.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("ghost@example.com", "Password123"), "ua", null));

        assertEquals(ErrorCode.UNAUTHENTICATED, ex.errorCode());
    }

    @Test
    void loginRejectsDisabledUser() {
        UserEntity disabled = user("alice@example.com");
        disabled.setStatus("DISABLED");
        when(userModuleApi.findByEmail("alice@example.com")).thenReturn(Optional.of(disabled));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("alice@example.com", "Password123"), "ua", null));

        assertEquals(ErrorCode.FORBIDDEN, ex.errorCode());
    }

    @Test
    void registerRejectsPasswordOverBcryptByteLimitBeforeHashing() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.register(new RegisterRequest("alice@example.com",
                        "密".repeat(40) + "A1", "Alice")));

        assertEquals(ErrorCode.VALIDATION_ERROR, ex.errorCode());
        verifyNoInteractions(userModuleApi);
    }

    @Test
    void loginRejectsPasswordOverBcryptByteLimit() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("alice@example.com", "密".repeat(30) + "A1"), "ua", null));

        assertEquals(ErrorCode.VALIDATION_ERROR, ex.errorCode());
        verifyNoInteractions(userModuleApi);
    }

    @Test
    void loginIssuesAccessAndRefreshTokens() {
        UUID family = UUID.randomUUID();
        when(userModuleApi.findByEmail("alice@example.com")).thenReturn(Optional.of(user("alice@example.com")));
        when(refreshTokenService.issue(1L, "ua", null))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh-1", family));
        when(accessTokenService.issue(any(), eq(family))).thenReturn("access-1");
        when(accessTokenService.accessTtlSeconds()).thenReturn(900L);

        AuthResult result = service.login(new LoginRequest("alice@example.com", "Password123"), "ua", null);

        assertEquals("access-1", result.accessToken());
        assertEquals("refresh-1", result.refreshToken());
        assertEquals(1L, result.user().id());
        verify(accessTokenService).issue(any(), eq(family));
        verify(refreshTokenService).issue(1L, "ua", null);
    }

    private UserEntity user(String email) {
        UserEntity entity = new UserEntity();
        entity.setId(1L);
        entity.setEmail(email);
        entity.setDisplayName("Alice");
        entity.setStatus("ACTIVE");
        entity.setPasswordHash(passwordEncoder.encode("Password123"));
        return entity;
    }
}
