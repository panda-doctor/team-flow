package com.teamflow.common.api;

import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.web.TraceIds;

import java.time.Instant;

/**
 * 统一响应封装，字段与 docs/API.md 1.2 / 1.3 对齐。
 */
public record ApiResponse<T>(String code, String message, T data, Instant timestamp, String traceId) {

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("SUCCESS", "success", data, Instant.now(), TraceIds.current());
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.name(), message, null, Instant.now(), TraceIds.current());
    }
}
