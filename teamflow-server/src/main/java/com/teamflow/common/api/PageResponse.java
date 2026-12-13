package com.teamflow.common.api;

import java.util.List;

/**
 * 统一分页结构，page 从 0 开始，与 docs/API.md 1.5 对齐。
 */
public record PageResponse<T>(List<T> items, int page, int size, long total, int totalPages) {

    public static <T> PageResponse<T> of(List<T> items, int page, int size, long total) {
        int totalPages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new PageResponse<>(items, page, size, total, totalPages);
    }
}
