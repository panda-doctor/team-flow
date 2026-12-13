package com.teamflow.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 请求级 TraceId，见 docs/TECHNICAL_DESIGN.md 13.1。
 * 只有来自受信反向代理时才沿用外层 X-Request-Id，其余一律重新生成。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Pattern SAFE_TRACE_ID = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    private final boolean trustInboundHeader;

    public TraceIdFilter(@Value("${app.trace.trust-inbound-header:false}") boolean trustInboundHeader) {
        this.trustInboundHeader = trustInboundHeader;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        MDC.put(TraceIds.MDC_KEY, traceId);
        response.setHeader(TraceIds.HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TraceIds.MDC_KEY);
        }
    }

    private String resolveTraceId(HttpServletRequest request) {
        if (trustInboundHeader) {
            String inbound = request.getHeader(TraceIds.HEADER);
            if (inbound != null && SAFE_TRACE_ID.matcher(inbound).matches()) {
                return inbound;
            }
        }
        return UUID.randomUUID().toString();
    }
}
