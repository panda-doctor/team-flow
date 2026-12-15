package com.teamflow.config;

import com.teamflow.auth.mapper.RefreshSessionMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtSessionValidatorTest {

    @Mock
    private RefreshSessionMapper sessionMapper;

    @Test
    void acceptsTokenWithActiveSessionFamilyAndActiveUser() {
        UUID family = UUID.randomUUID();
        when(sessionMapper.isAccessSessionActive(eq(42L), eq(family), any())).thenReturn(true);

        var result = new JwtSessionValidator(sessionMapper).validate(jwt(family.toString()));

        assertFalse(result.hasErrors());
    }

    @Test
    void rejectsTokenAfterFamilyRevocationOrUserDisable() {
        UUID family = UUID.randomUUID();
        when(sessionMapper.isAccessSessionActive(eq(42L), eq(family), any())).thenReturn(false);

        var result = new JwtSessionValidator(sessionMapper).validate(jwt(family.toString()));

        assertTrue(result.hasErrors());
    }

    @Test
    void rejectsTokenWithoutSessionFamily() {
        var result = new JwtSessionValidator(sessionMapper)
                .validate(Jwt.withTokenValue("token").header("alg", "HS256").subject("42").build());

        assertTrue(result.hasErrors());
    }

    private static Jwt jwt(String family) {
        return Jwt.withTokenValue("token").header("alg", "HS256").subject("42")
                .claim("sid", family).build();
    }
}
