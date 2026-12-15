package com.teamflow.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionSecurityGuardTest {

    @Test
    void rejectsDevelopmentSecretInProduction() {
        JwtProperties properties = new JwtProperties("teamflow",
                ProductionSecurityGuard.DEVELOPMENT_JWT_SECRET,
                Duration.ofMinutes(15), Duration.ofDays(7));

        assertThrows(IllegalStateException.class, () -> new ProductionSecurityGuard(properties, origins()));
    }

    @Test
    void acceptsDedicatedProductionSecret() {
        JwtProperties properties = new JwtProperties("teamflow",
                "production-only-random-secret-0123456789abcdef",
                Duration.ofMinutes(15), Duration.ofDays(7));

        assertDoesNotThrow(() -> new ProductionSecurityGuard(properties, origins()));
    }

    @Test
    void rejectsMissingOrWildcardWebSocketOrigins() {
        JwtProperties properties = new JwtProperties("teamflow",
                "production-only-random-secret-0123456789abcdef",
                Duration.ofMinutes(15), Duration.ofDays(7));

        assertThrows(IllegalStateException.class, () -> new ProductionSecurityGuard(properties, new String[0]));
        assertThrows(IllegalStateException.class, () -> new ProductionSecurityGuard(properties, new String[]{"*"}));
        assertThrows(IllegalStateException.class, () -> new ProductionSecurityGuard(properties, new String[]{""}));
    }

    private static String[] origins() {
        return new String[]{"https://teamflow.example.com"};
    }
}
