package com.teamflow.common.paging;

import com.teamflow.common.error.BusinessException;
import com.teamflow.common.error.ErrorCode;

/**
 * 统一分页参数，语义见 docs/API.md 1.5：page 从 0 开始，size 默认 20 且上限 100。
 * 分页在 SQL 层用 LIMIT/OFFSET 实现，不引入第三方分页插件。
 */
public record PageQuery(int page, int size, String sort) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public static PageQuery of(Integer page, Integer size, String sort) {
        int resolvedPage = page == null ? 0 : page;
        if (resolvedPage < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "page 不能小于 0");
        }
        int resolvedSize = size == null ? DEFAULT_SIZE : size;
        if (resolvedSize < 1 || resolvedSize > MAX_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "size 必须在 1 到 100 之间");
        }
        return new PageQuery(resolvedPage, resolvedSize, sort);
    }

    public long offset() {
        return (long) page * size;
    }
}
