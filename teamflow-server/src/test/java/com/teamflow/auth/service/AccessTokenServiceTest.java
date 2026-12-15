package com.teamflow.auth.service;

import com.teamflow.config.JwtConfig;
import com.teamflow.config.JwtProperties;
import com.teamflow.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 验证 JWT 的签发与校验：签名、签发方、过期与篡改都必须被拒绝。 */
class AccessTokenServiceTest {

    private static final String SECRET = "0123456789012345678901234567890123456789";

    private final JwtProperties properties = new JwtProperties(
            "teamflow", SECRET, Duration.ofMinutes(15), Duration.ofDays(7));
    private final JwtConfig config = new JwtConfig();
    private final JwtEncoder encoder = config.jwtEncoder(properties);
    private final JwtDecoder decoder = config.jwtDecoderWithoutSessionValidation(properties);
    private final AccessTokenService service = new AccessTokenService(encoder, properties);

    @Test
    void issuedTokenCarriesSubjectIssuerAndEmail() {
        UUID family = UUID.randomUUID();
        Jwt jwt = decoder.decode(service.issue(user(), family));

        assertEquals("42", jwt.getSubject());
        assertEquals("teamflow", jwt.getClaimAsString("iss"));
        assertEquals("alice@example.com", jwt.getClaimAsString("email"));
        assertEquals(family.toString(), jwt.getClaimAsString("sid"));
        assertEquals(900L, service.accessTtlSeconds());
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        JwtProperties other = new JwtProperties(
                "teamflow", "another-secret-another-secret-another-secret", Duration.ofMinutes(15), Duration.ofDays(7));
        String forged = new AccessTokenService(config.jwtEncoder(other), other)
                .issue(user(), UUID.randomUUID());

        assertThrows(JwtException.class, () -> decoder.decode(forged));
    }

    @Test
    void rejectsExpiredToken() {
        JwtProperties shortLived = new JwtProperties(
                "teamflow", SECRET, Duration.ofMillis(50), Duration.ofDays(7));
        String token = new AccessTokenService(config.jwtEncoder(shortLived), shortLived)
                .issue(user(), UUID.randomUUID());
        // 生产解码器保留默认 60s 时钟偏移容忍；这里用零偏移解码器验证过期本身会被拒绝
        NimbusJwtDecoder strictDecoder = NimbusJwtDecoder
                .withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        strictDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("teamflow"), new JwtTimestampValidator(Duration.ZERO)));

        sleep(200);

        assertThrows(JwtException.class, () -> strictDecoder.decode(token));
    }

    @Test
    void rejectsTokenFromAnotherIssuer() {
        JwtProperties otherIssuer = new JwtProperties(
                "other-issuer", SECRET, Duration.ofMinutes(15), Duration.ofDays(7));
        String token = new AccessTokenService(config.jwtEncoder(otherIssuer), otherIssuer)
                .issue(user(), UUID.randomUUID());

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    private static UserEntity user() {
        UserEntity user = new UserEntity();
        user.setId(42L);
        user.setEmail("alice@example.com");
        user.setDisplayName("Alice");
        return user;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
