package com.teamflow.common.web;

import org.slf4j.MDC;

/** TraceId 常量与读取入口；实际写入与清理由 {@link TraceIdFilter} 完成。 */
public final class TraceIds {

    public static final String MDC_KEY = "traceId";
    public static final String HEADER = "X-Request-Id";

    private TraceIds() {
    }

    public static String current() {
        String value = MDC.get(MDC_KEY);
        return value == null ? "" : value;
    }
}
