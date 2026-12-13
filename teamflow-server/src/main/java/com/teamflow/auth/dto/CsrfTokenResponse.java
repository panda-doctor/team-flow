package com.teamflow.auth.dto;

/**
 * CSRF 令牌信息：前端把 token 放进 headerName 指定的请求头。
 */
public record CsrfTokenResponse(String headerName, String parameterName, String token) {
}
