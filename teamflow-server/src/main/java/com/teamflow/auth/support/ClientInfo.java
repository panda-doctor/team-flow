package com.teamflow.auth.support;

import jakarta.servlet.http.HttpServletRequest;

import java.util.regex.Pattern;

/**
 * 提取客户端 IP 与 User-Agent。IP 只接受合法 IPv4/IPv6 字面量，避免把任意头部写进 inet 列。
 */
public final class ClientInfo {

    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:]{2,45}$");

    private ClientInfo() {
    }

    public static String ip(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (remote == null) {
            return "unknown";
        }
        String candidate = remote.trim();
        return isIpLiteral(candidate) ? candidate : "unknown";
    }

    public static String ipOrNull(String ip) {
        return ip != null && isIpLiteral(ip) ? ip : null;
    }

    public static String userAgent(HttpServletRequest request) {
        String userAgent = request.getHeader("User-Agent");
        if (userAgent == null || userAgent.isBlank()) {
            return "unknown";
        }
        return userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent;
    }

    private static boolean isIpLiteral(String value) {
        return IPV4.matcher(value).matches() || IPV6.matcher(value).matches();
    }
}
