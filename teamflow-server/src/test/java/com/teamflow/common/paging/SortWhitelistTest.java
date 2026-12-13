package com.teamflow.common.paging;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SortWhitelistTest {

    private static final Map<String, String> ALLOWED = Map.of(
            "createdAt", "created_at",
            "name", "name");

    @Test
    void resolvesWhitelistedFieldAndDirection() {
        assertEquals("created_at DESC", SortWhitelist.resolve("createdAt,desc", ALLOWED, "id ASC"));
        assertEquals("name ASC", SortWhitelist.resolve("name", ALLOWED, "id ASC"));
    }

    @Test
    void fallsBackToDefaultClause() {
        assertEquals("created_at DESC", SortWhitelist.resolve(null, ALLOWED, "created_at DESC"));
        assertEquals("created_at DESC", SortWhitelist.resolve("  ", ALLOWED, "created_at DESC"));
    }

    @Test
    void appendsStableColumn() {
        assertEquals("created_at DESC, id ASC",
                SortWhitelist.resolve("createdAt,desc", ALLOWED, "created_at DESC", "id"));
    }

    @Test
    void rejectsUnknownFieldAndDirection() {
        BusinessException unknown = assertThrows(BusinessException.class,
                () -> SortWhitelist.resolve("password_hash", ALLOWED, "id ASC"));
        assertEquals(ErrorCode.VALIDATION_ERROR, unknown.errorCode());

        BusinessException badDirection = assertThrows(BusinessException.class,
                () -> SortWhitelist.resolve("name,sideways", ALLOWED, "id ASC"));
        assertEquals(ErrorCode.VALIDATION_ERROR, badDirection.errorCode());
    }

    @Test
    void rejectsSqlInjectionAttempt() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> SortWhitelist.resolve("name; DROP TABLE users", ALLOWED, "id ASC"));

        assertEquals(ErrorCode.VALIDATION_ERROR, ex.errorCode());
    }
}
