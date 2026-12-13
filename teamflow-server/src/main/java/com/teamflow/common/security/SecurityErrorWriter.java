package com.teamflow.common.security;

import com.teamflow.common.error.ErrorCode;
import com.teamflow.common.web.TraceIds;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/**
 * 安全过滤器链中的 401/403 也返回统一响应体，避免出现默认 HTML 错误页。
 * 这里手写 JSON，避免在过滤器阶段依赖 Web 消息转换器。
 */
@Component
public class SecurityErrorWriter implements AuthenticationEntryPoint, AccessDeniedHandler {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        write(response, ErrorCode.UNAUTHENTICATED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        write(response, ErrorCode.FORBIDDEN);
    }

    private void write(HttpServletResponse response, ErrorCode code) throws IOException {
        String traceId = TraceIds.current();
        String body = "{\"code\":\"" + code.name() + "\",\"message\":\"" + code.name()
                + "\",\"data\":null,\"timestamp\":\"" + Instant.now() + "\",\"traceId\":\"" + traceId + "\"}";
        response.setStatus(code.httpStatus().value());
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(body);
    }
}
