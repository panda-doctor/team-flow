package com.teamflow.common.paging;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;

import java.util.Locale;
import java.util.Map;

/**
 * 排序字段白名单：只允许把 API 字段名映射到固定 SQL 列，方向仅 asc/desc。
 * 禁止把客户端输入直接拼接进 ORDER BY。
 */
public final class SortWhitelist {

    private SortWhitelist() {
    }

    public static String resolve(String sort, Map<String, String> allowed, String defaultClause) {
        return resolve(sort, allowed, defaultClause, null);
    }

    public static String resolve(String sort, Map<String, String> allowed, String defaultClause, String stableColumn) {
        String clause = sort == null || sort.isBlank() ? defaultClause : parse(sort, allowed);
        if (stableColumn != null && !stableColumn.isBlank()) {
            clause = clause + ", " + stableColumn + " ASC";
        }
        return clause;
    }

    private static String parse(String sort, Map<String, String> allowed) {
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        String direction = parts.length > 1 ? parts[1].trim().toLowerCase(Locale.ROOT) : "asc";
        if (!"asc".equals(direction) && !"desc".equals(direction)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "排序方向只能是 asc 或 desc");
        }
        String column = allowed.get(field);
        if (column == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的排序字段: " + field);
        }
        return column + " " + direction.toUpperCase(Locale.ROOT);
    }
}
